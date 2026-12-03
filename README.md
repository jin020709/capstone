# 🌏 GlobalPrice

해외 쇼핑몰을 한 번에 검색해서, **배송비 · 할인 · 환율 · 관세 · 부가세 · 결제 수수료까지 더한 "한국 도착 예상 구매비용(원)"** 으로 정렬해 보여주는 해외직구 가격비교 웹서비스입니다.

<br>

## 프로젝트 소개

- 해외 직구는 상품 가격만 보면 싸 보여도 배송비, 관세, 부가세, 카드 수수료가 붙으면 실제 결제액이 크게 달라집니다.
- GlobalPrice는 검색할 때 eBay · Shopify · AliExpress · Etsy를 동시에 조회하고, 판매처별 **실제로 낼 돈**을 원화로 계산해 낮은 순으로 보여줍니다.
- CPU · 그래픽카드는 다나와처럼 소켓 · 코어 수 · 칩셋 같은 **상세검색 항목**으로 좁혀 볼 수 있습니다.
- 회원으로 가입하면 관심 상품을 저장하고, 목표 가격이나 할인 행사가 생기면 알림을 받을 수 있습니다.
- 대진대학교 캡스톤디자인 **TEAM SODA** 프로젝트입니다.

<br>

## 팀원 구성과 역할

<div align="center">

| **조경진** | **김명준** | **서승재** | **이석호** |
|  :------: |  :------: |  :------: |  :------: |
| [<img src="https://github.com/jin020709.png" height=150 width=150> <br/> @jin020709](https://github.com/jin020709) | [<img src="https://avatars.githubusercontent.com/u/64572923?v=4" height=150 width=150> <br/> @mjun7227](https://github.com/mjun7227) | [<img src="https://avatars.githubusercontent.com/u/304592174?v=4" height=150 width=150> <br/> @ratio-per-intellectum](https://github.com/ratio-per-intellectum) | [<img src="https://avatars.githubusercontent.com/u/166719072?v=4" height=150 width=150> <br/> @dtg024](https://github.com/dtg024) |
| **팀장**<br>백엔드 · 서버 | API 연동<br>프론트엔드 | 프론트엔드 | DB |

</div>

<br>

## 1. 개발 환경

**Language** <div><img src="https://img.shields.io/badge/Java_25-007396?style=for-the-badge&logo=openjdk&logoColor=white"> <img src="https://img.shields.io/badge/HTML/CSS/JS-E34F26?style=for-the-badge&logo=html5&logoColor=white"></div>

**Framework** <div><img src="https://img.shields.io/badge/Spring_Boot_4.1-6DB33F?style=for-the-badge&logo=springboot&logoColor=white"> <img src="https://img.shields.io/badge/Gradle_9.2-02303A?style=for-the-badge&logo=gradle&logoColor=white"></div>

**Database** <div><img src="https://img.shields.io/badge/MySQL_8.0-4479A1?style=for-the-badge&logo=mysql&logoColor=white"></div>

**Deploy** <div><img src="https://img.shields.io/badge/Railway-0B0D0E?style=for-the-badge&logo=railway&logoColor=white"> <img src="https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white"></div>

**Tools** <div><img src="https://img.shields.io/badge/Eclipse-2C2255?style=for-the-badge&logo=eclipseide&logoColor=white"> <img src="https://img.shields.io/badge/DBeaver-382923?style=for-the-badge&logo=dbeaver&logoColor=white"></div>

**Collaboration** <div><img src="https://img.shields.io/badge/GitHub-181717?style=for-the-badge&logo=GitHub&logoColor=white"></div>

**외부 API** <div><img src="https://img.shields.io/badge/eBay_Browse_API-E53238?style=for-the-badge&logo=ebay&logoColor=white"> <img src="https://img.shields.io/badge/Shopify-7AB55C?style=for-the-badge&logo=shopify&logoColor=white"> <img src="https://img.shields.io/badge/AliExpress-E62E04?style=for-the-badge&logo=aliexpress&logoColor=white"> <img src="https://img.shields.io/badge/Etsy-F1641E?style=for-the-badge&logo=etsy&logoColor=white"> <img src="https://img.shields.io/badge/한국수출입은행_환율-005BAC?style=for-the-badge"></div>

<br>

## 2. 개발 기간

- 전체 개발 기간 : **2026.11.02 ~ 2026.12.07**

| 기간 | 내용 | 발표 |
|---|---|---|
| 11.02 ~ 11.09 | 주제 선정 · 해외직구 비용 구조 조사 · 연동할 쇼핑몰 API 조사 | 11/09 주제 발표 |
| 11.10 ~ 11.16 | 요구사항 정리 · DB(ERD) · API · 화면 설계, 가격 계산 방법 정리 | 11/16 설계 발표 |
| 11.17 ~ 11.23 | 쇼핑몰 4곳 동시 검색 · 예상 구매비용 계산 구현, 한영 검색어 변환 · 같은 상품 묶기 보완 | 11/23 검색 · 계산 보완 발표 |
| 11.24 ~ 11.30 | 정확도 · 속도 품질 기준 정리, 유스케이스 · 시퀀스 작성, 이상 가격 · 액세서리 걸러내기, 회원 · 관심 상품 · 알림 | 11/30 품질 기준 · 유스케이스 발표 |
| 12.01 ~ 12.06 | PC부품 상세검색 · 연관 검색어 · 인기 상품, 지역판 배지 · 다크 모드, Railway 배포 | 12/06 최종 발표 |
| ~ 12.07 | 문서 정리 · 마무리 | |

<br>

## 3. 요구사항 명세 및 구조

<details>
  <summary>시스템 구조</summary>

![system](docs/images/system-architecture.png)

```
브라우저 (HTML · CSS · JS)
   │  같은 서버에서 화면과 API를 함께 제공 (CORS 없음)
   ▼
Spring Boot 서버 (Java 25)
   ├─ 검색 : eBay · Shopify · AliExpress · Etsy 동시 조회 (가상 스레드)
   ├─ 가격 계산 : 환율 · 관세 · 부가세 · 수수료 반영, 이상 가격 판정
   ├─ 상세검색 : CPU · 그래픽카드 항목 추출 · 필터 · 개수
   ├─ 캐시 : 같은 검색어 10분 (Caffeine)
   ├─ 스케줄러 : 환율 수집 · 관심 상품 가격 갱신 · 행사 알림 · 검색 노출 수 저장
   └─ 로그인 : HttpSession + BCrypt
   ▼
MySQL 8.0 (테이블 30개)
```

</details>

<br>

<details>
  <summary>유스케이스</summary>

**전체 유스케이스**

![usecase](docs/images/usecase-diagram.png)

액터는 **사용자**(로그인 무관) · **회원**(사용자 기능 + 회원 전용 기능, 일반화) · **쇼핑몰 API**(eBay 외 3곳, 외부 시스템)입니다. 쇼핑몰 4곳 조회는 같은 검색어의 캐시가 없을 때만 실행되므로 «extend» [캐시 미스], 환율 수집 · 관심 상품 가격 갱신은 사람이 시작하지 않는 자동 작업(스케줄러)으로 따로 표시했습니다.

**S1 상품 검색 · S2 상품 상세 조회**

![usecase-search](docs/images/usecase-detail-search.png)

검색은 예상 구매비용 계산 · 이상 가격 표시 · 결과 정렬을 항상 실행하고(«include»), 쇼핑몰 4곳 조회 · 한영 변환 · 모델코드 일치 검색 · 필터 · 쿠폰은 조건이 맞을 때만 실행합니다(«extend»). 상세는 판매처별 구매비용 · 다른 구성 비교 · 30일 최저가 · 행사를 항상 보여주고, API 연동 판매처만 가격을 다시 조회합니다.

**M2 가격 알림 설정 · M3 알림함 확인**

![usecase-alert](docs/images/usecase-detail-alert.png)

가격 알림은 목표가 · 30일 최저가 · 행사 시작 · 쿠폰 마감 4종을 일반화한 것입니다. 알림은 자동 작업 B2가 6시간마다 관심 상품을 다시 조회해 조건을 만족하면 만들고, 회원은 알림함에서 확인 · 읽음 처리합니다.

</details>

<br>

<details>
  <summary>시퀀스 다이어그램</summary>

**1. 상품 검색**

![sequence-search](docs/images/sequence-1-search.png)

쇼핑몰마다 동시에(최대 6초) 조회하고, 10분 캐시가 있으면 쇼핑몰을 부르지 않습니다. 받은 상품은 걸러내기 → 저장 → 구매비용 계산 → 같은 상품 묶기 · 이상 가격 · 정렬 순으로 처리하며, 일부 쇼핑몰이 실패해도 나머지 결과로 200을 돌려줍니다.

**2. 상품 상세**

![sequence-detail](docs/images/sequence-2-detail.png)

저장된 판매처 가격으로 바로 계산하고, API 연동 판매처가 있으면 가장 오래전에 받은 순으로 최대 6곳을 3초 안에 다시 조회합니다. 3초 안에 못 받으면 저장된 가격을 쓰고 "N시간 전 가격"으로 표시합니다.

**3. 로그인 · 가격 알림 설정**

![sequence-login-alert](docs/images/sequence-3-login-alert.png)

로그인에 성공하면 세션 ID를 교체하고 30분 세션 쿠키를 줍니다(실패 이유는 알리지 않고 같은 401). 관심 상품 · 알림 요청은 로그인 검사(LoginInterceptor)를 먼저 통과해야 하고, 같은 조건의 알림이 있으면 새로 만들지 않고 수정합니다.

</details>

<br>

<details>
  <summary>예상 구매비용 계산 방법</summary>

| 단계 | 내용 |
|---|---|
| 1 | 과세가격 = 상품가 − 할인 + 배송비 |
| 2 | 면세 판정: 상품가(배송비 제외)가 미국발 $200, 그 외 $150 이하면 관세 · 부가세 0 |
| 3 | 관세 = 과세가격 × 관세율 (스마트폰 · 노트북 · 태블릿은 0%) |
| 4 | 부가세 = (과세가격 + 관세) × 10% |
| 5 | 세액 1만 원 미만이면 0원 (소액 면제) |
| 6 | 결제 수수료 1% |
| 7 | 원화 환산: 한국수출입은행 전신환매도율(tts) 적용 |

예) $799 + 배송비 $15, 환율 1,400원 → **약 ₩1,264,956**

**정확도 목표:** 계산 오차 0원 · 세금 ±1% · 실제 결제액 대비 예상 오차 ±3%

</details>

<br>

<details>
  <summary>ERD</summary>

![erd](GlobalPrice_DB/GlobalPrice_DB/GlobalPrice_ERD_detail.jpg)

</details>

<br>

## 4. 구현 기능

### [검색 · 가격 비교]
- 검색어를 입력하면 4개 쇼핑몰을 동시에 조회하고, 판매처별 **예상 구매비용이 낮은 순**으로 보여줍니다.
- 새 상품 위주로 보여주며, 한국으로 배송할 수 없는 상품은 제외합니다.
- 판매처 · 구매 국가 · 가격 · 무료배송 · 쿠폰 적용 필터와 정렬을 지원합니다.
- 같은 검색어는 10분 동안 캐시해서 두 번째부터 1초 안에 응답합니다. (처음 검색은 약 5초 이내)
- 한글 검색어는 DB 별칭 사전(`search_aliases`)으로 영문으로 바꿔 검색합니다. (예: 아이폰 → iphone, 케이스 → case)
- 사전에 없는 한글 단어는 DeepL로 번역하고, 결과를 사전에 저장해 다음부터는 바로 씁니다. (`DEEPL_API_KEY`가 있을 때)
- `$@#` 처럼 **기호만 있는 검색어**는 쇼핑몰을 부르지 않고 바로 안내합니다. (`SM-S938B` · `S25+` · `AT&T` 처럼 글자가 섞인 검색어는 그대로 검색)
- 일부 쇼핑몰 API가 실패해도 나머지 결과는 그대로 보여줍니다. (부분 응답)
- 판매처가 달라도 같은 모델 + 같은 용량이면 상품 하나로 묶습니다. 아이폰 · 갤럭시 · 픽셀 · 맥북 · 아이패드는 전용 규칙, 그 밖의 휴대폰 · 태블릿은 Google Play 지원 기기 목록(약 2.7만 모델)으로 찾습니다.

| 검색 결과 |
| --- |
| ![search](docs/images/search.png) |

<br>

### [PC부품 상세검색 · 연관 검색어]
- 검색어가 CPU · 그래픽카드로 판정되면(예: `cpu`, `라이젠`, `글카`) 다나와식 **상세검색** 항목을 함께 보여줍니다. 쿨러 · 메인보드 · 파워처럼 부품 주변기기를 찾는 검색어는 판정하지 않습니다.
  - CPU : 제조사 · 코드 네임 · CPU 시리즈 · CPU 종류 · 소켓 · 코어 수 · 스레드 수 · 내장그래픽
  - 그래픽카드 : 제조사 · 칩셋 제조사 · 제품 시리즈 · 칩셋 · 메모리 용량
- 항목 값은 상품을 저장할 때 상품명에서 뽑아 `product_specs` 에 넣습니다 (CPU 모델 137개 · 그래픽카드 칩셋 57개 표 기준).
- 같은 항목 안에서 여러 값을 고르면 OR, 다른 항목끼리는 AND 로 거릅니다. 각 값 옆 개수는 다나와처럼 **그 항목의 선택만 빼고 나머지 선택을 적용한 개수**이고, 페이지가 아니라 전체 결과 기준입니다.
- 값은 최신 코드 네임 · 상위 등급부터, 순위가 없는 항목은 개수 많은 순으로 보여줍니다.
- 카테고리가 판정되면 **연관 검색어**(예: 라이젠 9800X3D, 코어 울트라 265K)도 함께 보여줍니다.

| 상세검색 |
| --- |
| ![facets](docs/images/facets.png) |

<br>

### [상품 상세 · 가격 이력]
- 판매처별 상품가, 배송비, 관세, 부가세, 수수료를 항목별로 보여줍니다.
- 기간별(1개월 · 3개월 · 6개월 · 1년) 최저 예상 구매비용 변화를 확인할 수 있습니다.
- 환율 기준 시각을 함께 표시하고, "예상 금액이며 환율 · 카드사에 따라 ±3% 달라질 수 있어요" 안내를 보여줍니다.

| 상품 상세 |
| --- |
| ![detail](docs/images/detail.png) |

<br>

### [국내판 · 미국판 · 해외판 배지]
- 상품 상세의 판매처 줄에 **국내판 · 미국판 · 해외판** 배지를 붙입니다. 판매처 상품명으로 판정합니다.
  - 삼성 모델번호 끝 글자 (SM-S938**N** 국내판 · **U** 미국판 · **B** 등 해외판)
  - 애플 부품번호 지역 코드 (MG6A4**KH**/A 국내판 · **LL**/A 미국판 · J · CH · ZP 해외판)
  - 번호가 없으면 상품명 문구 ("Korean Version" · "US Version" · "Global Version")
- 단서가 없으면 배지를 붙이지 않습니다. DB 에 저장하지 않고 응답을 만들 때마다 판정합니다.

| 지역판 배지 |
| --- |
| ![region](docs/images/region.png) |

<br>

### [이상 가격 · 걸러내기]
- 할부 · 계약금 표기, 같은 상품 판매처 3곳 이상일 때 중간값의 1/3 미만, 같은 모델 다른 용량보다 터무니없이 싼 가격은 **"이상 가격"** 으로 표시하고 최저가 비교에서 뺍니다. (목록에는 남김)
- **그래픽카드**는 칩셋별 최저가 하한선(`gpu_chips.min_price_usd`, 정가의 35% · 단종 시리즈는 20%)보다 싸면 판매처가 1곳뿐이어도 이상 가격으로 표시합니다. (예: RTX 5070 을 $60 에 파는 매물)
- 케이스 · 필름 같은 액세서리와 **그래픽카드 본체가 아닌 매물**(쉘 · 팬 개조품 · PCB 없는 매물 · 백플레이트 · 라이저 · 차액 결제 등)은 검색 결과와 인기 상품에서 뺍니다. 키워드는 `application.yml` 의 `accessory-keywords` 에서 관리합니다.

<br>

### [메인 화면 · 행사 · 인기 상품]
- 메인 화면에는 **오늘부터 30일 안에 진행되는 직구 행사**를 보여주고, 그 기간에 행사가 없으면 가장 가까운 예정 행사 1건을 보여줍니다.
- **인기 상품** 10개는 최근 7일 동안 검색 결과에 나온 횟수가 많은 순, 같으면 판매처가 많은 순으로 고릅니다. 기록이 부족하면 판매처가 많은 상품으로 채웁니다. (노출 수는 메모리에 모았다가 몇 초마다 한 번에 저장해 검색 속도에 영향이 없음)

| 행사 |
| --- |
| ![events](docs/images/events.png) |

<br>

### [다크 모드 · 테마]
- 헤더의 해 · 달 아이콘으로 기본 ↔ 다크 모드를 바꿉니다. 처음에는 기기 설정(다크 / 라이트)을 따르고, 직접 고르면 그 선택을 기억합니다.
- 색 테마는 헤더 로고와 같은 그린으로 통일했습니다.

<br>

### [회원가입 & 로그인]
- 이메일과 비밀번호로 회원가입을 하고, 비밀번호는 BCrypt로 암호화해 저장합니다.
- 로그인하면 세션이 유지되고, 로그인이 필요한 화면은 로그인 페이지로 안내합니다.

| 회원가입 · 로그인 |
| --- |
| ![login](docs/images/login.png) |

<br>

### [관심 상품 · 가격 알림]
- 상품을 관심 상품으로 저장하고, 목표 가격을 정해 두면 가격이 내려갔을 때 알림을 받습니다.
- 쇼핑몰의 할인 행사가 시작되는 날, 쿠폰이 마감되기 하루 전에 알림을 받을 수 있습니다.
- 관심 상품 가격은 6시간마다 갱신하고, 행사 알림은 매일 오전 9시에 확인합니다.

| 마이페이지 |
| --- |
| ![mypage](docs/images/mypage.png) |

<br>

### [환율 자동 수집]
- 한국수출입은행 환율을 평일 11:30에 수집하고, 실패하면 15:00에 다시 시도합니다.
- 서버를 켜면 최근 영업일 환율을 자동으로 받아 저장합니다.

<br>

## 5. 쇼핑몰 연동 상태

| 쇼핑몰 | 상태 |
|---|---|
| eBay | 운영 키로 실제 검색 확인 (키 필요) |
| Shopify | 실제 검색 확인 (키 없이 동작) |
| AliExpress | 제휴 앱 키로 실제 검색 확인 (키 필요) |
| Etsy | 실제 검색 확인 (키 필요), 수공예 · 빈티지 상품 위주 |
| 한국수출입은행 환율 | 실제 키로 확인 (22개 통화) |
| Google Play 지원 기기 목록 | 키 없음. 서버가 처음 켜질 때(테이블이 비어 있으면) 내려받아 DB 에 넣고, 그 뒤 7일마다 갱신 |

키가 없는 쇼핑몰은 오류 없이 검색 결과에 `skipped` 로만 표시됩니다.

<br>

## 6. 실행 방법

## 6-A. 로컬 실행

### 6-1. DB 준비
**MySQL 8.0.16 이상**이 필요합니다. (MariaDB는 지원하지 않습니다.)
`GlobalPrice_DB/GlobalPrice_DB` 폴더의 SQL을 **이 순서대로** 실행합니다.

```
01_create_database.sql
02_create_tables.sql
03_seed_data.sql        (한 번만 · 테스트 데이터. 06보다 먼저)
03_migration_001.sql    (환율 tts 컬럼 추가)
04_seed_dev.sql         (쇼핑몰 · API 소스 · 규칙 · 테스트 행사)
05_migration_002.sql    (검색어 별칭 테이블)
06_migration_003.sql    (옵션 정규화 컬럼)
07_migration_004.sql    (같은 상품 묶기 컬럼 · 필수: 없으면 검색이 실패해요)
08_migration_005.sql    (한영 검색어 별칭 · 필수: 없으면 한글 검색어가 번역되지 않아요)
09_migration_006.sql    (갤럭시 모델번호 · 없으면 일부 갤럭시 모델이 같은 상품으로 안 묶여요)
10_migration_007.sql    (휴대폰 · 태블릿 모델 목록 테이블 · 행은 서버가 Google Play 기기 목록에서 자동으로 채워요)
11_migration_008.sql    (PC부품 상세검색 · 12월 테스트 행사)
```

마이그레이션은 이미 적용돼 있으면 건너뛰므로 여러 번 실행해도 안전합니다. 시연용 가짜 가격 이력이 필요하면 상품을 몇 번 검색한 뒤 `90_demo_price_history.sql`을 실행합니다 (운영 DB에는 넣지 마세요).

### 6-2. 환경 변수 등록
API 키와 DB 비밀번호는 **저장소에 올리지 않고 환경 변수로만** 받습니다. (키는 팀 채팅으로 따로 받으세요.)

| 환경 변수 | 설명 | 없으면 |
|---|---|---|
| `DB_URL` | JDBC 주소 | `jdbc:mysql://localhost:3306/globalprice?...` |
| `DB_USER` · `DB_PASSWORD` | MySQL 계정 (기본 `root` / 빈 비밀번호) | 기본값 사용 |
| `EBAY_CLIENT_ID` · `EBAY_CLIENT_SECRET` | eBay 운영 App ID · Cert ID | eBay 검색 안 함 |
| `EBAY_SANDBOX` | 실제 검색은 `false` | 기본 `true` → 결과 0건 |
| `ALI_APP_KEY` · `ALI_APP_SECRET` | AliExpress 제휴 앱 키 | AliExpress 검색 안 함 |
| `ETSY_API_KEY` | `keystring:shared_secret` 형식 | Etsy 검색 안 함 |
| `KOREAEXIM_KEY` | 한국수출입은행 환율 인증키 | 환율 수집 안 함 |
| `DEVICE_CATALOG_ENABLED` | `false`면 기기 목록을 내려받지 않음 (DB 에 있는 행만 씀) | 켜짐 |
| `DEEPL_API_KEY` | DeepL API 키 (무료 키 월 글자 한도(받은 키는 100만 자), 넘으면 과금 없이 멈춤) | 사전에 없는 한글은 번역 안 함 |

Windows PowerShell에서 한 번만 등록하면 재부팅 후에도 유지됩니다. 값은 변수마다 한 줄씩 넣습니다.

```powershell
[Environment]::SetEnvironmentVariable('DB_PASSWORD', '값', 'User')
```

등록한 뒤에는 **열려 있던 터미널과 IDE를 다시 켜야** 새 값이 적용됩니다.

### 6-3. 서버 실행
```powershell
cd globalprice-backend
.\gradlew.bat bootRun          # Windows PowerShell
./gradlew bootRun              # Mac · Linux
```

처음 켤 때 서버가 Google Play 기기 목록(약 5MB)을 인터넷에서 받아 DB 에 넣습니다 (약 15초 뒤, 로그 `기기 모델 목록을 새로 받았어요`). 받기 전이거나 인터넷이 없으면 아이폰 · 갤럭시 · 픽셀 · 맥북 · 아이패드 밖의 휴대폰은 같은 상품으로 묶이지 않습니다.

Eclipse에서는 `File → Import → Gradle → Existing Gradle Project`로 `globalprice-backend`를 가져온 뒤, **Gradle Tasks 창의 `application → bootRun`** 으로 실행합니다. (화면 파일은 Gradle 빌드가 `GlobalPrice_frontend`에서 복사하므로, `Run As → Java Application`으로 바로 실행하면 화면이 안 나올 수 있어요.)

### 6-4. 접속
브라우저에서 http://localhost:8080 을 엽니다. 화면과 API를 같은 서버에서 제공합니다.

<br>

## 6-B. 클라우드 배포 (Railway)

### 구성
Railway 프로젝트에 서비스 2개를 둡니다.

| 서비스 | 내용 |
|---|---|
| `capstone` | GitHub 레포 연결. 저장소 맨 위의 `Dockerfile` 로 빌드 (Java 25) |
| `MySQL` | Railway MySQL (볼륨 포함, 재배포해도 데이터 유지) |

- `Dockerfile` : 2단계 빌드입니다. JDK 25 이미지에서 `bootJar` 를 만들고(테스트 건너뜀), JRE 25 이미지에서 실행합니다. 포트는 Railway 가 주는 `PORT`, 없으면 8080 입니다. 화면 파일(`GlobalPrice_frontend`)도 빌드에 쓰기 때문에 저장소 맨 위에 둡니다.
- `.dockerignore` : `.git` · 키 파일(`api_key.txt` · `*.key` · `.env`) · 빌드 결과 · IDE 설정을 이미지에 넣지 않습니다. API 키는 이미지가 아니라 Railway 환경 변수로만 받습니다.

### capstone 환경 변수
로컬(6-2)과 같은 키를 넣고, DB 는 Railway 변수 참조로 넣습니다.

```
DB_URL=jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/globalprice?serverTimezone=Asia/Seoul&characterEncoding=UTF-8&allowPublicKeyRetrieval=true&useSSL=false
DB_USER=root
DB_PASSWORD=${{MySQL.MYSQL_ROOT_PASSWORD}}
EBAY_SANDBOX=false
```

- `EBAY_SANDBOX=false` 는 **필수**입니다. (없으면 eBay 결과 0건)
- 선택: 메모리를 줄이려면 `JAVA_TOOL_OPTIONS=-Xmx320m -XX:MaxMetaspaceSize=160m -XX:+UseSerialGC` 를 넣을 수 있습니다.

### 접속 주소
`capstone` → **Settings → Networking → Generate Domain** (포트 8080) 으로 공개 주소를 만듭니다.

### DB 마이그레이션
Railway 는 SQL 파일을 자동으로 실행하지 않습니다. 새 SQL 이 생기면

1. `MySQL` 서비스에서 **Public Access** 를 잠깐 켭니다.
2. DBeaver 로 접속해 **새 SQL 만** 실행합니다.
3. Public Access 를 다시 끕니다.

서버는 내부 주소(`mysql.railway.internal`)로 접속하므로 Public Access 를 켜고 꺼도 영향이 없습니다.

### 자동 배포
- `main` 에 push 하면 자동으로 다시 배포됩니다.
- 새 SQL 이 있으면 **Railway DB 에 먼저 실행하고 그다음 push** 합니다. (코드가 먼저 배포되면 새 테이블이 없어 오류가 날 수 있음)

### 주의
- 다시 배포하면 검색 캐시와 로그인 세션이 초기화됩니다. (다시 로그인 필요)
- 비용은 사용량(주로 메모리) 기준입니다.

<br>

## 7. API 요약

| 메서드 · 주소 | 설명 |
|---|---|
| GET `/api/products?q=` | 상품 검색 (판매처 · 국가 · 가격 · 정렬 · 페이지 옵션, 상세검색 `f.<key>`) |
| GET `/api/products/{id}` | 상품 상세 |
| GET `/api/products/{id}/price-history` | 기간별 가격 이력 |
| GET `/api/exchange-rates` · `/api/home` | 환율 · 홈 화면 (행사 · 인기 상품) |
| POST `/api/auth/signup` · `login` · `logout` | 회원가입 · 로그인 · 로그아웃 |
| GET `/api/auth/me` | 내 정보 |
| GET · POST · DELETE `/api/wishlist` | 관심 상품 |
| GET · POST · DELETE `/api/alerts` | 가격 알림 |
| GET · PATCH `/api/notifications` | 받은 알림 · 읽음 처리 |
| GET `/api/health` | 서버 상태 확인 |

**검색 상세검색 필터** — `f.<항목 키>=값1|값2`

```
GET /api/products?q=cpu&f.socket=AMD(소켓AM5)|인텔(소켓1851)&f.cores=8코어
```

- 같은 항목 안은 OR, 다른 항목끼리는 AND. 값은 글자 그대로 비교합니다.
- 필터는 페이지를 나누기 전에 적용하므로 `totalElements` · `totalPages` 도 필터 결과 기준입니다.
- 카테고리(CPU · 그래픽카드)로 판정되지 않은 검색에서는 무시합니다.

**검색 응답에 추가된 필드**

| 필드 | 설명 |
|---|---|
| `facetGroups` | 상세검색 항목. `[{ key, label, options: [{ value, count }] }]`. 항목 순서는 `category_spec_keys`, `count` 는 그 항목의 선택만 뺀 전체 결과 기준. 카테고리가 아니면 빈 배열 |
| `relatedKeywords` | 연관 검색어 문자열 배열 (`related_keywords` 순서). 카테고리가 아니면 빈 배열 |

```json
"facetGroups": [
  { "key": "socket", "label": "소켓 구분",
    "options": [ { "value": "AMD(소켓AM5)", "count": 14 } ] }
],
"relatedKeywords": ["라이젠 9800X3D", "라이젠 7500F", "코어 울트라 265K"]
```

오류 응답은 `{ status, code, message, timestamp }` 형식입니다. 필드 단위 명세는 [BACKEND_SPEC.md](BACKEND_SPEC.md) 6장에 있습니다.

<br>

## 8. 폴더 구조

```
capstone
├─ globalprice-backend/        Spring Boot 백엔드 (화면도 함께 제공)
│   └─ src/main/java/com/teamsoda/globalprice
│        ├─ config · exception · common
│        ├─ auth · wishlist · alert
│        ├─ source (ebay · shopify · aliexpress · etsy)
│        ├─ rate · pricing · catalog · search
│        ├─ scheduler
│        └─ web
├─ GlobalPrice_frontend/       프론트엔드 원본 (HTML · CSS · JS)
├─ GlobalPrice_DB/             MySQL 스크립트 · ERD
├─ docs/images/                README 그림 (화면 · 시스템 구조 · 유스케이스 · 시퀀스)
├─ Dockerfile                  배포용 이미지 (Railway)
├─ .dockerignore               이미지에 넣지 않을 파일
├─ BACKEND_SPEC.md             명세서 (백엔드 · 외부 API · 가격 계산 · 프론트 API 필드, 유일한 기준 문서)
└─ README.md
```

> 화면 파일은 `GlobalPrice_frontend/static/` 한 곳에만 있습니다. 서버를 빌드할 때 Gradle이 백엔드로 복사하면서 `js/config.js`의 `USE_MOCK`만 `false`로 바꿔요. 프론트를 고친 뒤 따로 복사할 필요 없이 서버만 다시 켜면 됩니다.

<br>

## 9. 알려진 한계 · 개선 예정

- 같은 날 여러 상품을 사는 **합산 과세**는 계산하지 않습니다. (상품 1개 기준 예상 금액)
- 통관 시 확정 세액을 보장하지 않으며, 화면의 금액은 **예상 금액**입니다.
- "cpu"처럼 넓은 검색어는 쇼핑몰 검색 결과 특성상 **오래된 상품이 많이** 나옵니다. 모델명(예: 9800X3D)으로 검색하면 더 정확합니다.
- AliExpress 카테고리 번호는 아직 확인 중이라 꺼 두었습니다. (`category_source_ids.is_active = FALSE`, eBay 만 카테고리 번호로 좁혀 검색)
- DB 통합 테스트는 **Docker** 가 있어야 실행됩니다. (Testcontainers 로 MySQL 을 띄움. 없으면 건너뜀, `GP_TEST_DB_URL` 로 테스트 DB 를 직접 지정할 수도 있음)

<br>

## 10. 프로젝트 후기

### 🌏 조경진

프로젝트 후기 :

<br>

### 🌏 김명준

프로젝트 후기 :

<br>

### 🌏 서승재

프로젝트 후기 :

<br>

### 🌏 이석호

프로젝트 후기 :

<br>
