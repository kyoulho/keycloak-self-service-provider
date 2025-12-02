# Keycloak Self-Service Provider

[English](#english) | [한국어](#korean)

---

<a name="english"></a>
## English

### Overview
This Keycloak SPI provides a REST API for user self-management, acting as a backend for User Portals (My Page). It allows users to view/update their profile, verify their password, and change their phone number with OTP verification.

### Features
- **Profile Management**: `GET /me`, `PUT /me` (Update email, organization, etc.)
- **Password Verification**: `POST /password-verify` (Required before sensitive actions)
- **Phone Number Change**: `POST /phone-otp/send`, `POST /phone-otp/verify` (OTP via BizTalk)
- **Account Deletion**: `DELETE /me`

### Dependencies
This module requires a message sender implementation for **Phone OTP**.
- **Keycloak Kakao OTP Provider**: Implements the `MessageSenderProvider` SPI. This JAR must be deployed alongside this provider to enable phone number updates.
- If missing, phone verification requests will fail.

### Configuration
**OTP Template**:
`SelfAccountResource` shares configuration with the `kakao-phone-otp` execution.
1. Keycloak Admin Console -> Authentication -> Flows
2. Select Flow containing `Kakao Phone OTP`
3. Configure (Gear Icon) -> Set **OTP Template Code**. This template will be used for self-service phone verification.

### Installation
1. Copy the JAR file to the `providers` directory.
2. Ensure `keycloak-kakao-otp-provider` JAR is also installed.
3. Run `kc.sh build`.

### Build
**Prerequisite**: You must publish `keycloak-kakao-otp-provider` to your local Maven repository first.
```bash
cd ../keycloak-kakao-otp-provider
./gradlew publishToMavenLocal
```

Then build this project:
```bash
./gradlew shadowJar
```

---

<a name="korean"></a>
## Korean (한국어)

### 개요
이 Keycloak SPI는 사용자 포털(마이페이지)의 백엔드 역할을 하는 사용자 자가 관리 REST API를 제공합니다. 프로필 조회/수정, 비밀번호 재확인, 휴대폰 번호 변경(OTP 인증) 기능을 포함합니다.

### 주요 기능
- **프로필 관리**: `GET /me`, `PUT /me` (이메일, 소속 등 수정)
- **비밀번호 재확인**: `POST /password-verify` (민감 정보 접근 전 필수)
- **휴대폰 번호 변경**: `POST /phone-otp/send`, `POST /phone-otp/verify` (비즈톡 OTP)
- **회원 탈퇴**: `DELETE /me`

### 의존성 (Dependencies)
이 모듈은 **휴대폰 인증(OTP)** 기능을 위해 메시지 발송 기능이 필요합니다.
- **Keycloak Kakao OTP Provider**: `MessageSenderProvider` SPI의 구현체입니다. 이 JAR 파일이 함께 배포되어야 휴대폰 번호 변경 시 OTP 발송이 가능합니다.
- 만약 이 Provider가 없으면, 휴대폰 인증 요청 시 에러가 발생합니다.

### 설정 (Configuration)
**OTP 템플릿 설정**:
`SelfAccountResource`는 `kakao-phone-otp` (Kakao Phone OTP) 실행(Execution)의 설정을 공유합니다.
1. Keycloak Admin Console -> Authentication -> Flows
2. `Kakao Phone OTP`가 포함된 Flow 선택
3. 설정(Gear Icon)에서 **OTP 템플릿 코드**를 입력하면, 마이페이지에서 휴대폰 인증 시 해당 템플릿이 사용됩니다.

### 설치 방법
1. 빌드된 JAR 파일을 `providers` 디렉토리에 복사합니다.
2. `keycloak-kakao-otp-provider` JAR 파일도 함께 설치되어 있는지 확인합니다.
3. `kc.sh build` 명령을 실행합니다.

### 빌드 (Build)
**선행 조건**: 먼저 `keycloak-kakao-otp-provider`를 로컬 Maven 저장소에 배포해야 합니다.
```bash
cd ../keycloak-kakao-otp-provider
./gradlew publishToMavenLocal
```

그 후 이 프로젝트를 빌드합니다:
```bash
./gradlew shadowJar
```

## License
MIT
