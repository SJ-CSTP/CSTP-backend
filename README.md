# CSTP-backend

창의나눔튜터링 플랫폼의 API 서버. 설계 문서는 CSTP-docs(비공개)가 원본이다.

| 모듈 | 내용 |
| --- | --- |
| `api` | REST API 서버 |
| `report` | 센터 양식 docx 생성(DB 를 모르는 라이브러리) |

채점 워커는 [CSTP-judge](https://github.com/SJ-CSTP/CSTP-judge) 에 있다. Java 21 과 Docker 가 필요하다. `./gradlew build`
