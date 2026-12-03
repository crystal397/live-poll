# Live Poll

행사장에서 참가자가 QR을 찍고 휴대폰으로 **익명** 답변을 보내면, 큰 화면에 결과가 실시간으로 쌓이는 웹 앱입니다.
토크콘서트, 타운홀, 워크숍처럼 "질문을 던지고 같이 이야기하는" 진행에 맞춰 만들었습니다.

- 참가자: 로그인·앱 설치 없이 QR → 답변 (이름을 받지 않음)
- 진행자 화면: 워드클라우드 · 주관식 카드 · 객관식 막대 · 척도(평균)
- 운영자: 질문 넘기기, 결과 가리기/공개, 부적절한 답변 숨기기, CSV 내려받기
- 소리(진행자 화면에서만): 대기 음악, 질문 중 잔잔한 음악(켰을 때만), 새 답변 알림음. 기본 곡은 출처 표시 조건(CC BY)의 무료 음원이고, 장면별로 직접 올린 파일로 바꿀 수 있음 → [MUSIC_CREDITS.md](MUSIC_CREDITS.md)

행사 당일 맥북에서 실행하는 방법은 **[docs/행사당일-실행안내.md](docs/행사당일-실행안내.md)** 를 보세요.

## 화면

| 주소 | 누가 | 내용 |
|---|---|---|
| `/` | 참가자 | 참가 코드 6자리 입력 |
| `/j/{코드}` | 참가자 | QR로 바로 들어오는 답변 화면 |
| `/present/{코드}` | 프로젝터 | 대기 화면(QR) → 질문과 실시간 결과 |
| `/admin` | 운영자 | 행사·질문 만들기, 진행, 답변 관리, 배경 이미지, CSV |

진행자 화면 단축키 (관리자로 로그인한 브라우저에서): `→`/`스페이스`/`PageDown` 다음 · `←`/`PageUp` 이전 · `H` 결과 가리기/보이기 · `F` 전체화면 · `M` 음소거.
무선 프레젠터(PageUp/PageDown 을 보내는 리모컨)로도 넘길 수 있습니다.

## 구성

```
브라우저 ──▶ frontend (nginx :80, React 빌드 파일)
                 └─ /api/** ──▶ backend (Spring Boot :8080) ──▶ db (PostgreSQL 16)
                                     └─ 배경 이미지: uploads 볼륨
```

| 폴더 | 기술 |
|---|---|
| `backend/` | Java 17, Spring Boot 4, Spring Data JPA, Flyway, PostgreSQL |
| `frontend/` | React 19, TypeScript, Vite, React Router, d3-cloud(워드클라우드), qrcode.react |
| `docker-compose.yml` | db + backend + frontend 3개 컨테이너 |

### 왜 이렇게 만들었나

- **실시간 갱신은 폴링(polling)**: 참가자 휴대폰은 1.5초, 진행자 화면은 1초마다 서버에 "바뀐 것 있나요?"를 묻습니다.
  행사 당일 쓰는 Cloudflare 무료 터널(Quick Tunnel)이 SSE를 지원하지 않고 동시 요청을 200개로 제한하기 때문에,
  연결을 계속 붙잡는 방식(SSE/WebSocket) 대신 짧게 묻고 끊는 방식을 골랐습니다.
- **버전 번호로 부담 줄이기**: 질문이 바뀔 때만 버전이 올라갑니다. 휴대폰이 가진 버전과 같으면 서버는 DB를 읽지 않고 `204 No Content`만 돌려줍니다 (`LiveRegistry`).
- **익명**: 브라우저가 만든 랜덤 ID만 저장해 같은 질문에 두 번 답하는 것만 막습니다. CSV에도 이 ID는 넣지 않습니다.
- **배경 이미지 검사**: 확장자가 아니라 파일 앞부분(매직 넘버)을 보고 PNG/JPG/WEBP/GIF만 받습니다. SVG는 스크립트를 담을 수 있어 받지 않습니다.

## 개발 환경에서 실행 (Docker 없이)

JDK 17, Node 20 이상이 필요합니다. DB는 메모리 DB(H2)를 씁니다. 관리자 비밀번호는 `admin` 입니다.

```bash
# 터미널 1: 백엔드 (http://localhost:8080)
cd backend
./gradlew bootRun --args='--spring.profiles.active=local'

# 터미널 2: 프론트엔드 (http://localhost:5173, /api 는 8080 으로 전달)
cd frontend
npm install
npm run dev
```

### 휴대폰으로 QR 테스트하기 (Docker 없이)

개발 서버는 이 PC 안에서만 열리므로, 휴대폰으로 QR을 찍어 보려면 빌드한 화면을 띄우고 Cloudflare 터널을 연결합니다.
[cloudflared](https://github.com/cloudflare/cloudflared/releases) 실행 파일 하나만 있으면 되고 설치는 필요 없습니다.

```bash
cd frontend
npm run build
npx vite preview                                   # http://localhost:5173 (빌드 결과 + /api 전달)
cloudflared tunnel --url http://localhost:5173     # 다른 터미널. https://○○○.trycloudflare.com 주소가 나옴
```

PC 에서 터널 주소의 `/admin` 으로 들어가 진행자 화면을 열면 QR 이 그 주소로 만들어집니다.
live-poll 과 live-quiz 를 동시에 띄울 때는 한쪽 백엔드를 다른 포트로 바꾸고 화면 서버에 알려 줍니다:
`./gradlew bootRun --args="--spring.profiles.active=local --server.port=8081"` + `API_PORT=8081 npx vite preview --port 5174`.

## 테스트

```bash
cd backend && ./gradlew test      # 답변 검사·집계 단위 테스트 + 전체 흐름 테스트(H2, 실제 PostgreSQL 16 각각)
cd frontend && npm run build      # 타입 검사 + 빌드
```

`PostgresFlowTest` 는 테스트 중에만 PostgreSQL 16 을 내려받아 띄우므로 Docker 가 없어도 됩니다.

## API 요약

| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/api/p/{code}/state?v=&pid=` | 참가자 상태 (버전이 같으면 204) |
| POST | `/api/p/{code}/responses` | 답변 제출 `{questionId, participantId, answers[]}` |
| GET | `/api/p/{code}/screen` | 진행자 화면 상태 + 결과 (가린 결과는 빠짐) |
| POST | `/api/admin/login` | `{password}` → `{token}` |
| * | `/api/admin/**` | `Authorization: Bearer {token}` 필요 |
