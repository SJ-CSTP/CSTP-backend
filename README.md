# CSTP-backend

창의나눔튜터링 플랫폼의 API 서버. 설계 문서는 CSTP-docs(비공개)가 원본이다.

| 모듈 | 내용 |
| --- | --- |
| `api` | REST API 서버(Java 21, Spring Boot 4.1, MySQL 8.4, Redis 7) |
| `report` | 센터 양식 docx 생성(DB 를 모르는 라이브러리) |

채점 워커는 [CSTP-judge](https://github.com/SJ-CSTP/CSTP-judge) 에 있다.

## 로컬에서 실행

Java 21 과 Docker 가 필요하다.

```bash
cp .env.example .env        # 값을 채운다. 커밋하지 않는다
docker compose up -d --wait # MySQL 13306, Redis 16379, S3 호환 저장소 19000(관리 화면 19001)
SPRING_PROFILES_ACTIVE=local ./gradlew :api:bootRun
```

- API `http://localhost:8080/api`, 문서 `http://localhost:8080/swagger-ui.html`
- 관리 포트 `http://localhost:18081/actuator/health`, `/actuator/prometheus`
- DB 가 비어 있으면 계정 `tutor`, `tutee1`, `tutee2`, `tutee3`(비밀번호 `password`)과 팀 둘(초대코드 `C0DE24`, `DATA27`), 회차, 보고서, 과제, 제출을 넣는다. 화면의 목 데이터와 같다. 처음부터 다시 하려면 `docker compose down -v`.
- 화면을 붙이려면 CSTP-frontend 의 `frontend` 에서 `npm run dev`(`/api` 를 8080 으로 넘긴다).

## 검사

```bash
./gradlew build jacocoTestReport   # 통합 테스트가 MySQL, Redis, S3 호환 저장소 컨테이너를 한 번 띄운다
```

- 줄 커버리지가 모듈마다 70% 보다 낮으면 실패한다.
- `openapi.json` 이 코드와 다르면 실패한다. API 를 바꿨으면 `./gradlew :api:test --tests '*OpenApiFileTest' -Dopenapi.update=true` 로 다시 만들어 함께 커밋한다.
- 이수 판정은 CSTP-frontend 의 `lib/compliance.ts` 를 돌려 얻은 `compliance/cases.json` 과 비교한다.

통합 테스트는 `IntegrationTest` 를 상속한다. 실제 HTTP 로 부르고, 시계는 `clock` 으로 옮긴다.

## 설정

운영 환경변수는 CSTP-frontend 의 `deploy/api/docker-compose.yml` 과 이름이 같다. 그 밖에 바꿀 수 있는 값은 `application.yml` 에 있다.

| 프로필 | `PORTAL_CLIENT` | 접속 IP |
| --- | --- | --- |
| `local` | 기본 `mock` | 접속한 주소 |
| `dev` | `sejong` 필수 | nginx 가 붙인 `X-Forwarded-For` 의 마지막 값 |
| `prod` | `sejong` 필수 | 위와 같음 |

- `PORTAL_CLIENT`(`mock`, `sejong`)로 재학생 인증 방식을 고른다. `mock` 은 8자리 학번과 4자 이상 비밀번호면 통과하므로 `local` 과 테스트에서만 쓸 수 있고, 그 밖에서 값이 없거나 `mock` 이면 서버가 시작하지 않는다.
- **`sejong` 은 실제 포털에서 확인하지 않았다.** 공개 라이브러리 [sejong-portal-login](https://github.com/Chuseok22/sejong-portal-login) 의 흐름을 보고 만들어 가짜 서버로만 시험했다. 운영 전에 실제 계정으로 확인해야 한다. 특히 SSO 주소는 라이브러리와 달리 https 를 쓰고 인증서를 검증한다.
- API 서버 포트(8080)는 nginx 를 거쳐서만 열어야 한다. 직접 열면 `X-Forwarded-For` 를 속여 횟수 제한을 피할 수 있다.
- 학기와 이수 기준은 `semesters`, `programs`, `program_tracks`, `program_checklist_items` 테이블에서 고친다. 새 학기는 행을 추가한다.
- 증빙 사진은 풀어서 확인하고 새 JPEG 로 만들어(방향 바로잡기, 메타데이터 제거, 워터마크) 저장한다. 워터마크 글꼴은 나눔고딕(OFL)을 함께 넣었다.
- 저장소 주소(`STORAGE_ENDPOINT`)는 브라우저에서도 열려야 한다. 사진과 파일은 10분짜리 presigned URL 로 바로 받는다.
- Redis 가 응답하지 않아도 제출은 저장되고(되살아나면 복구 작업이 채점을 요청한다) 회차 종료와 보고서도 된다. 로그인, 재학생 인증, 출석 코드는 횟수를 셀 수 없어 503 이다. 출석은 튜터가 직접 넣을 수 있다.
- 채점은 Redis 큐로만 주고받는다(형식은 CSTP-docs 의 `tech/api/judge-queue.md`). 채점 이벤트는 API 서버 한 대가 읽는다고 보고 만들었다. 여러 대로 늘리려면 processing 목록을 서버별로 나눠야 한다.

## 이미지

CI 가 `ghcr.io/sj-cstp/tutoring-backend` 에 올린다. `main` 은 `dev` 와 커밋 SHA, 태그 `v1.2.3` 은 `v1.2.3` 과 `prod`.
