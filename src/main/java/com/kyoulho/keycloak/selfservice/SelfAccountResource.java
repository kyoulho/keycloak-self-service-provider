package com.kyoulho.keycloak.selfservice;

import com.kyoulho.keycloak.spi.MessageSenderProvider;
import com.kyoulho.keycloak.support.ExecutionConfigLookup;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.keycloak.authentication.actiontoken.execactions.ExecuteActionsActionToken;
import org.keycloak.common.util.Time;
import org.keycloak.email.EmailTemplateProvider;
import org.keycloak.models.*;
import org.keycloak.services.Urls;
import org.keycloak.services.managers.AppAuthManager;
import org.keycloak.services.managers.AuthenticationManager;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Path("/") // Actual path: /realms/{realm}/self-account/*
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class SelfAccountResource {

    private static final String REAUTH_FLAG = "reauth_ok";
    private static final String NOTE_PHONE_OTP_PHONE = "self.phone_otp.phone";
    private static final String NOTE_PHONE_OTP_CODE = "self.phone_otp.code";
    private static final String NOTE_PHONE_OTP_EXPIRES = "self.phone_otp.exp";
    private static final String NOTE_PHONE_OTP_VERIFIED = "self.phone_otp.ok";
    private static final long PHONE_OTP_TTL_SECONDS = 300; // 5 min

    // Configuration keys (must match KakaoPhoneOtpFormAction)
    private static final String PROVIDER_ID_OTP = "kakao-phone-otp";


    private final KeycloakSession session;
    private final java.util.Set<String> allowedAttributes;
    private final boolean reauthRequired;
    private final SecureRandom rnd = new SecureRandom();

    public SelfAccountResource(KeycloakSession session, java.util.Set<String> allowedAttributes, boolean reauthRequired) {
        this.session = session;
        this.allowedAttributes = allowedAttributes;
        this.reauthRequired = reauthRequired;
    }

    private AuthenticationManager.AuthResult authenticateBearer() {
        return new AppAuthManager.BearerTokenAuthenticator(session).authenticate();
    }

    private void requireReauth(AuthenticationManager.AuthResult auth) {
        if (!reauthRequired) return;

        UserSessionModel userSession = auth.getSession();
        if (userSession == null) {
            throw new WebApplicationException(Response.Status.FORBIDDEN);
        }
        String flag = userSession.getNote(REAUTH_FLAG);
        if (!"true".equals(flag)) {
            throw new WebApplicationException(
                    Response.status(Response.Status.FORBIDDEN)
                            .entity(Map.of("error", "REAUTH_REQUIRED"))
                            .build()
            );
        }
    }

    private void upsertAttr(UserModel user, String key, List<String> values) {
        if (values == null) return;
        // Only update if allowed
        if (!allowedAttributes.isEmpty() && !allowedAttributes.contains(key)) return;

        user.setAttribute(key, values);
    }

    private SelfProfileDto toSelfProfile(UserModel user) {
        return new SelfProfileDto(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getAttributes()
        );
    }

    private static String digits(String s) {
        return s == null ? "" : s.replaceAll("\\D+", "");
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    @POST
    @Path("/password-verify")
    public Response verifyPassword(Map<String, String> body) {
        if (!reauthRequired) return Response.noContent().build();

        String password = body != null ? body.get("password") : null;
        if (password == null || password.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "PASSWORD_REQUIRED"))
                    .build();
        }

        AuthenticationManager.AuthResult auth = authenticateBearer();
        if (auth == null) {
            return Response.status(Response.Status.UNAUTHORIZED).build();
        }

        UserModel user = auth.getUser();
        UserCredentialModel cred = UserCredentialModel.password(password);
        if (!user.credentialManager().isValid(cred)) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(Map.of("error", "INVALID_PASSWORD"))
                    .build();
        }

        UserSessionModel userSession = auth.getSession();
        if (userSession != null) {
            userSession.setNote(REAUTH_FLAG, "true");
        }

        return Response.noContent().build();
    }

    @GET
    @Path("/me")
    public Response getMe() {
        AuthenticationManager.AuthResult auth = authenticateBearer();
        if (auth == null) return Response.status(Response.Status.UNAUTHORIZED).build();

        requireReauth(auth);

        UserModel user = auth.getUser();
        SelfProfileDto dto = toSelfProfile(user);
        return Response.ok(dto).build();
    }

    @PUT
    @Path("/me")
    public Response updateMe(SelfUpdateRequestDto req) {
        AuthenticationManager.AuthResult auth = authenticateBearer();
        if (auth == null) return Response.status(Response.Status.UNAUTHORIZED).build();

        requireReauth(auth);

        UserModel user = auth.getUser();

        if (req.email() != null && !Objects.equals(user.getEmail(), req.email())) {
            user.setEmail(req.email());
            user.setEmailVerified(false);
        }
        
        if (req.firstName() != null) user.setFirstName(req.firstName());
        if (req.lastName() != null) user.setLastName(req.lastName());

        if (req.attributes() != null) {
            for (Map.Entry<String, List<String>> entry : req.attributes().entrySet()) {
                upsertAttr(user, entry.getKey(), entry.getValue());
            }
        }

        SelfProfileDto dto = toSelfProfile(user);
        return Response.ok(dto).build();
    }

    @DELETE
    @Path("/me")
    public Response deleteMe() {
        AuthenticationManager.AuthResult auth = authenticateBearer();
        if (auth == null) return Response.status(Response.Status.UNAUTHORIZED).build();

        requireReauth(auth);

        RealmModel realm = session.getContext().getRealm();
        UserModel user = auth.getUser();
        UserSessionModel userSession = auth.getSession();

        if (userSession != null) {
            session.sessions().removeUserSession(realm, userSession);
        }

        boolean removed = session.users().removeUser(realm, user);
        if (!removed) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(Map.of("error", "DELETE_FAILED"))
                    .build();
        }

        return Response.noContent().build();
    }

    @POST
    @Path("/phone-otp/send")
    public Response sendPhoneOtp(Map<String, String> body) {
        String phoneNumber = body != null ? body.get("phoneNumber") : null;
        if (isBlank(phoneNumber)) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "휴대폰 번호가 필요합니다."))
                    .build();
        }

        AuthenticationManager.AuthResult auth = authenticateBearer();
        if (auth == null) return Response.status(Response.Status.UNAUTHORIZED).build();

        requireReauth(auth);

        RealmModel realm = session.getContext().getRealm();
        UserSessionModel userSession = auth.getSession();
        if (userSession == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "유효한 사용자 세션이 없습니다."))
                    .build();
        }

        String phone = digits(phoneNumber);
        if (phone.isEmpty()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "휴대폰 번호 형식이 올바르지 않습니다."))
                    .build();
        }

        String code = String.format("%06d", rnd.nextInt(1_000_000));
        long exp = Instant.now().plusSeconds(PHONE_OTP_TTL_SECONDS).toEpochMilli();

        Map<String, String> cfg = ExecutionConfigLookup.findConfig(realm, PROVIDER_ID_OTP);
        if (cfg.isEmpty()) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(Map.of("ok", false, "message", "휴대폰 인증 설정이 없습니다."))
                    .build();
        }

        try {
            // Use SPI instead of direct BiztalkSender
            MessageSenderProvider sender = session.getProvider(MessageSenderProvider.class);
            if (sender == null) {
                 return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(Map.of("ok", false, "message", "메시지 발송 Provider를 찾을 수 없습니다."))
                    .build();
            }

            // Pass config as overrides
            String tmplCode = cfg.get("tmplOtp");
            String title = cfg.get("titleOtp");
            String content = cfg.get("contentOtp");
            
            // Fallback to env vars if not set in UI config
            if (tmplCode == null) tmplCode = System.getenv("KC_SPI_MESSAGE_SENDER_BIZTALK_TMPL_OTP");
            if (title == null) title = System.getenv("KC_SPI_MESSAGE_SENDER_BIZTALK_TITLE_OTP");
            if (content == null) content = System.getenv("KC_SPI_MESSAGE_SENDER_BIZTALK_CONTENT_OTP");

            if (tmplCode == null || title == null || content == null) {
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                        .entity(Map.of("ok", false, "message", "OTP 템플릿 설정이 없습니다."))
                        .build();
            }

            java.util.Map<String, String> params = new java.util.HashMap<>();
            params.put("code", code);
            
            sender.sendTemplateMessage(phone, tmplCode, title, content, params);

            userSession.setNote(NOTE_PHONE_OTP_PHONE, phone);
            userSession.setNote(NOTE_PHONE_OTP_CODE, code);
            userSession.setNote(NOTE_PHONE_OTP_EXPIRES, Long.toString(exp));
            userSession.removeNote(NOTE_PHONE_OTP_VERIFIED);

            return Response.ok(Map.of("ok", true)).build();
        } catch (Exception e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(Map.of("ok", false, "message", "인증번호 발송에 실패했습니다."))
                    .build();
        }
    }

    @POST
    @Path("/phone-otp/verify")
    public Response verifyPhoneOtp(Map<String, String> body) {
        String code = body != null ? body.get("code") : null;
        if (isBlank(code)) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "인증번호가 필요합니다."))
                    .build();
        }

        AuthenticationManager.AuthResult auth = authenticateBearer();
        if (auth == null) return Response.status(Response.Status.UNAUTHORIZED).build();

        requireReauth(auth);

        UserSessionModel userSession = auth.getSession();
        if (userSession == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "유효한 사용자 세션이 없습니다."))
                    .build();
        }

        String expect = userSession.getNote(NOTE_PHONE_OTP_CODE);
        String expStr = userSession.getNote(NOTE_PHONE_OTP_EXPIRES);
        if (expect == null || expStr == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "발급된 인증번호가 없습니다."))
                    .build();
        }

        long now = Instant.now().toEpochMilli();
        long exp;
        try {
            exp = Long.parseLong(expStr);
        } catch (NumberFormatException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "인증번호 정보가 올바르지 않습니다."))
                    .build();
        }

        if (now > exp) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "인증번호가 만료되었습니다."))
                    .build();
        }

        if (!expect.equals(code)) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("ok", false, "message", "인증번호가 일치하지 않습니다."))
                    .build();
        }

        userSession.setNote(NOTE_PHONE_OTP_VERIFIED, "true");
        return Response.ok(Map.of("ok", true)).build();
    }

    @POST
    @Path("/reset-password-email")
    public Response sendResetPasswordEmail(Map<String, String> body) {
        AuthenticationManager.AuthResult auth = authenticateBearer();
        if (auth == null) return Response.status(Response.Status.UNAUTHORIZED).build();

        requireReauth(auth);

        RealmModel realm = session.getContext().getRealm();
        UserModel user = auth.getUser();
        
        ClientModel client = session.getContext().getClient();
        String clientId = (client != null) ? client.getClientId() : auth.getToken().getIssuedFor();

        try {
            int validity = realm.getActionTokenGeneratedByAdminLifespan();
            int absoluteExpirationInSecs = Time.currentTime() + validity;
            
            String reqRedirectUri = body != null ? body.get("redirectUri") : null;
            String redirectUri = reqRedirectUri;
            
            if (redirectUri == null || redirectUri.isBlank()) {
                if (client != null && client.getRootUrl() != null && !client.getRootUrl().isBlank()) {
                    redirectUri = client.getRootUrl();
                }
            }
            if (redirectUri == null || redirectUri.isBlank()) {
                redirectUri = session.getContext().getUri().getBaseUri().toString();
            }

            ExecuteActionsActionToken token = new ExecuteActionsActionToken(
                    user.getId(),
                    absoluteExpirationInSecs,
                    List.of(UserModel.RequiredAction.UPDATE_PASSWORD.name()),
                    redirectUri,
                    clientId
            );
            
            token.issuer(Urls.realmIssuer(session.getContext().getUri().getBaseUri(), realm.getName()));

            String tokenString = session.tokens().encode(token);

            String link = Urls.loginActionsBase(session.getContext().getUri().getBaseUri())
                    .path(org.keycloak.services.resources.LoginActionsService.class, "executeActionToken")
                    .queryParam(Constants.KEY, tokenString)
                    .queryParam(Constants.CLIENT_ID, clientId)
                    .build(realm.getName())
                    .toString();

            long validityMinutes = TimeUnit.SECONDS.toMinutes(validity);
            session.getProvider(EmailTemplateProvider.class)
                    .setRealm(realm)
                    .setUser(user)
                    .sendPasswordReset(link, validityMinutes);

            return Response.ok(Map.of("ok", true)).build();

        } catch (Exception e) {
            e.printStackTrace();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(Map.of("error", "SEND_FAILED", "message", e.getMessage()))
                    .build();
        }
    }
}
