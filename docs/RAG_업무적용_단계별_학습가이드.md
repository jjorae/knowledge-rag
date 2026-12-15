# 업무 지식 RAG — MVP에서 업무 적용까지 단계별 학습 가이드

`RAG_Spring_AI_실습_학습가이드.pdf`의 STEP 01~08(MVP)을 마친 뒤 이어서 보는 문서입니다.
PDF의 STEP 09가 두 쪽으로 요약한 "검색 개선, 문서 관리, 권한"을 실제로 구현하고 검증할 수 있는 단계로 풀어 썼습니다.

- **기준 환경**: Java 21, Spring Boot 4.0.10, Spring AI 2.0.3, Gradle Kotlin DSL(이 저장소의 `build.gradle.kts`), Ollama(qwen3:8b, bge-m3), PostgreSQL + pgvector
- **코드 예시의 검증 범위**: Spring AI API는 로컬 Gradle 캐시의 2.0.3 jar에서 시그니처를 확인했습니다. 실행까지 검증한 것은 아닙니다. 항목별 상태는 [부록 A](#부록-a-코드-예시-검증-범위)에 있습니다.
- **기간**: 개인 학습 기준의 가늠치입니다. 일정 약속이 아니라 단계별 무게를 비교하는 용도로 보세요.

> **따라 입력하는 실습 교재**: 이 문서는 전체 지도입니다. 파일 전체 코드, 입력 순서, 실행 명령, 기대 결과가 담긴 실습 교재는 단계별로 따로 있습니다. 교재와 이 문서의 코드가 다르면 **교재를 따르세요.** 교재 코드는 실제로 컴파일하고 Gradle 태스크 구성을 확인한 것입니다.
>
> - [실습 1단계: 기반 정비](실습_01_기반정비.md)
> - [실습 2단계: 평가 체계](실습_02_평가체계.md) (자료: `실습자료/02_평가/`)

---

## 0. 출발점과 전체 지도

### 지금 MVP의 상태

| 영역 | 현재 코드 | 업무에 쓰기 어려운 이유 |
|---|---|---|
| 설정 | `application.yaml`에 DB 비밀번호 평문, 앱이 시작할 때 스키마 생성 | 비밀이 저장소에 남고, 스키마 변경 이력이 없음 |
| 검증 | 4~6줄짜리 샘플 3개 | 문서당 청크가 1개라 청크 분할·topK·threshold가 시험된 적이 없음 |
| 수집 | `DocumentController`가 Tika로 전체 텍스트를 뽑아 500토큰으로 분할 | 쪽·섹션 정보가 없고 표와 엑셀 구조가 사라짐 |
| 문서 관리 | 업로드할 때마다 새 UUID로 색인 | 중복이 쌓이고, 수정·삭제를 할 수 없음 |
| 검색 | `RetrievalService`가 벡터 검색만 수행 | 오류 코드, 테이블명, 클래스명 같은 정확한 문자열을 놓침 |
| 답변 | `ChatController`가 번호 붙인 근거를 넘기고 답을 그대로 반환 | 인용 번호가 맞는지 확인하지 않음 |
| 권한 | 인증 없음 | 접속할 수 있으면 누구나 모든 문서를 검색 |
| 운영 | 로그와 지표 없음 | 느려지거나 틀려도 원인을 찾을 수 없음 |

### 단계 지도

| 단계 | 주제 | 끝나면 달라지는 것 | 기간 |
|---|---|---|---|
| 1 | 기반 정비 | 비밀·설정·스키마가 코드에서 분리됨 | 0.5주 |
| 2 | 평가 체계 | 변경이 나아졌는지 숫자로 판단할 수 있음 | 1주 |
| 3 | 수집 품질 | 쪽 단위 출처, 표·엑셀 문서 처리 | 1.5주 |
| 4 | 문서 생명주기 | 중복·새 버전·삭제가 안전하게 동작 | 1주 |
| 5 | 검색 품질 | 식별자 질문과 의미 질문을 모두 찾음 | 1.5주 |
| 6 | 답변 신뢰성과 사용성 | 인용 검증, 스트리밍, 이어 묻기 | 1주 |
| 7 | 인증과 권한 | 사용자가 볼 수 있는 문서만 검색됨 | 1.5주 |
| 8 | 운영 준비 | 관측, 성능, 배포, 백업 | 1.5주 |
| 9 | (선택) Tool Calling | 실시간 업무 데이터 조회 | 1주 |
| 10 | 파일럿과 출시 판단 | 실제 사용자로 검증 | 2주 이상 |

### 진행 원칙

1. **고치기 전에 잰다.** 단계 2의 평가 체계를 먼저 만들고, 이후 모든 변경은 평가를 다시 돌려 비교합니다.
2. **한 번에 하나만 바꾼다.** 청크 크기와 검색 방식을 같이 바꾸면 어느 쪽 효과인지 알 수 없습니다.
3. **완료 기준을 채운 뒤 다음 단계로 간다.** 각 단계 끝의 체크리스트가 합격선입니다.
4. **단계 7을 마치기 전에는 민감한 문서를 넣지 않는다.** 그 전까지는 가상 문서나 회사가 승인한 비민감 문서만 쓰고, 앱은 `127.0.0.1`에만 띄웁니다.

---

## 단계 1. 기반 정비 — 비밀, 설정, 스키마

### 왜 필요한가

이후 단계에서 테이블과 설정이 계속 늘어납니다. 지금 정리하지 않으면 단계마다 같은 문제를 다시 만납니다.
그리고 현재 `application.yaml`의 DB 비밀번호는 이미 원격 저장소에 올라가 있습니다.

### 배울 것

- Spring 설정 외부화(환경변수, 프로파일)
- Flyway로 스키마를 버전 관리하는 방법
- 앱 계정에 필요한 권한만 주는 이유

### 실습 과제

**1) 비밀번호를 환경변수로 옮기고 값을 바꿉니다.** 커밋 이력에는 예전 값이 남으므로 같은 값을 계속 쓰면 안 됩니다.

```yaml
server:
  address: 127.0.0.1        # 단계 7에서 인증을 붙일 때까지 유지
spring:
  datasource:
    password: ${DB_PASSWORD}
  ai:
    vectorstore:
      pgvector:
        initialize-schema: false   # 스키마는 Flyway가 만든다
```

**2) Flyway를 추가합니다.** 두 의존성 모두 Spring Boot 4.0.10이 버전을 관리합니다.

```kotlin
implementation("org.springframework.boot:spring-boot-starter-flyway")
runtimeOnly("org.flywaydb:flyway-database-postgresql")
```

**3) 첫 마이그레이션을 작성합니다.** `src/main/resources/db/migration/V1__vector_store.sql`

```sql
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS hstore;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE vector_store (
    id uuid DEFAULT uuid_generate_v4() PRIMARY KEY,
    content text,
    metadata json,
    embedding vector(1024)
);
CREATE INDEX vector_store_embedding_idx ON vector_store USING hnsw (embedding vector_cosine_ops);
```

위 DDL은 Spring AI가 만드는 테이블의 컬럼 구성(`id`, `content`, `metadata json`, `embedding vector(n)`)에 맞춘 것입니다.
정확히 일치시키려면 지금 DB에서 직접 뽑아 쓰세요.

```
docker exec rag-postgres pg_dump -U rag -d rag --schema-only -t vector_store
```

**4) 실습 DB를 비우고 다시 시작합니다.** 이미 테이블이 있는 DB에는 Flyway가 바로 적용되지 않습니다.
이후 단계에서 어차피 전체를 다시 색인하므로, 실습 DB는 볼륨을 지우고 새로 만드는 편이 간단합니다(`docker compose down -v`는 데이터를 삭제합니다).

### 완료 기준

- [ ] 저장소 전체에서 비밀번호 문자열을 검색해도 나오지 않는다
- [ ] 빈 DB에서 앱을 띄우면 Flyway만으로 `vector_store`가 만들어진다
- [ ] `initialize-schema: false` 상태에서 업로드와 검색이 동작한다

### 자주 빠지는 함정

- `.env`를 커밋하는 실수. `.gitignore`에 있는지 확인합니다.
- 임베딩 차원(1024)은 모델에 묶여 있습니다. 모델을 바꾸면 새 마이그레이션과 전체 재색인이 필요합니다(단계 4).

---

## 단계 2. 평가 체계 — 고치기 전에 재는 법

### 왜 필요한가

샘플 3개로는 검색이 틀릴 수 없습니다. 문서가 3개뿐이면 topK=5가 전부를 돌려주기 때문입니다.
평가 체계가 없으면 이후 단계에서 무엇을 바꿔도 "좋아진 것 같다"는 느낌밖에 남지 않습니다.

### 배울 것

| 지표 | 의미 | 무엇을 알려주나 |
|---|---|---|
| Hit@K | 상위 K개 안에 정답 문서가 있는 질문의 비율 | 검색이 정답을 찾는가 |
| MRR | 첫 정답 순위의 역수 평균 | 정답이 얼마나 위에 오는가 |
| 답변 정확도 | 기대한 코드·수치·절차가 답에 들어 있는 비율 | 생성이 근거를 제대로 쓰는가 |
| 무근거 차단율 | 근거 없는 질문에 "확인할 수 없다"고 답한 비율 | 지어내지 않는가 |
| 지연 시간 | 검색과 생성을 나눠서 측정 | 어디가 느린가 |

### 실습 과제

**1) 평가용 문서 묶음을 만듭니다.** 30건 이상, 다음을 일부러 섞습니다.

- 여러 쪽짜리 PDF, 표가 있는 docx, xlsx
- 서로 비슷해서 헷갈리는 문서(예: 운영/개발 환경 배포 절차)
- 같은 문서의 구버전과 신버전
- 가상 문서 또는 회사가 승인한 비민감 문서

**2) 질문셋을 작성합니다.** `eval/questions.txt`, 30개 이상, `|` 구분.

```
# id|질문|정답 파일(없으면 비움)|답에 들어가야 할 문자열
q01|CSRF 오류 조치 방법과 검증코드는?|csrf.txt|LAB-CSRF-27
q02|인증서 체인 문제는 어느 팀이 담당해?|ssl.txt|플랫폼지원팀
q03|등록된 고객사 운영 비밀번호는?||
```

질문 유형을 고르게 넣습니다.

- 식별자 질문: 오류 코드, 문서번호, 테이블명을 그대로 묻는 질문
- 의미 질문: 문서와 다른 표현으로 묻는 질문("배포는 언제 나가?")
- 근거 없는 질문: 전체의 20% 정도

**3) 평가 러너를 만듭니다.** `src/test/java/.../RetrievalEvalTest.java`

```java
@SpringBootTest
@Tag("eval")
class RetrievalEvalTest {
    @Autowired RetrievalService retrieval;

    @Test
    void evaluate() throws Exception {
        int n = 0, hit = 0, blocked = 0, noAnswer = 0;
        double mrr = 0;
        for (String line : Files.readAllLines(Path.of("eval/questions.txt"))) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] c = line.split("\\|", -1);            // id, 질문, 정답 파일, 기대 문자열
            var files = retrieval.search(c[1]).stream()
                    .map(d -> String.valueOf(d.getMetadata().get("file_name"))).toList();
            if (c[2].isEmpty()) {                           // 근거 없는 질문
                noAnswer++;
                if (files.isEmpty()) blocked++;
                continue;
            }
            n++;
            int rank = files.indexOf(c[2]) + 1;             // 0이면 못 찾음
            if (rank > 0) { hit++; mrr += 1.0 / rank; }
            else System.out.println("MISS " + c[0] + " " + c[1] + " -> " + files);
        }
        System.out.printf("Hit@5=%.2f MRR=%.2f 무근거 차단=%d/%d%n",
                (double) hit / n, mrr / n, blocked, noAnswer);
    }
}
```

평가는 Ollama와 DB가 떠 있어야 하고 오래 걸리므로 일반 테스트와 분리합니다.

```kotlin
tasks.test { useJUnitPlatform { excludeTags("eval") } }
tasks.register<Test>("eval") {
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("eval") }
    testLogging { showStandardStreams = true }
    outputs.upToDateWhen { false }      // 매번 다시 실행
}
```

**4) 답변 평가를 추가합니다.** `/api/chat`의 답에 네 번째 열의 문자열이 들어 있는지 자동으로 확인하고, 20개 정도는 직접 읽어 봅니다.

**5) 기준선을 기록합니다.** [부록 B](#부록-b-실험-기록-양식)의 양식으로 `eval/results/`에 남깁니다.

### 완료 기준

- [ ] `./gradlew eval` 한 번으로 지표가 출력된다
- [ ] 현재 MVP의 기준선 수치와 실패한 질문 목록이 기록되어 있다
- [ ] 실패한 질문마다 "검색이 못 찾음"과 "찾았는데 답이 틀림" 중 어느 쪽인지 분류되어 있다

### 자주 빠지는 함정

- 문서의 문장을 그대로 복사해 질문을 만들면 점수가 부풀려집니다. 실제 사용자가 쓸 말투로 씁니다.
- 같은 질문셋으로 계속 튜닝하면 그 질문에만 맞춰집니다. 질문의 30% 정도는 따로 떼어 두고 단계가 끝날 때만 돌립니다.
- 이 러너는 파일 단위로 정답을 봅니다. 단계 3에서 쪽 정보가 생기면 쪽 단위로 정밀하게 바꿉니다.

---

## 단계 3. 수집 품질 — 파싱, 청킹, 메타데이터

### 왜 필요한가

검색은 색인된 청크의 품질을 넘어설 수 없습니다. 지금은 문서 전체가 한 덩어리 텍스트가 되어 쪽·섹션 정보가 없고, 출처도 "파일명 / chunk N"까지만 보여줍니다.

### 배울 것

- 형식별 파서 선택과 추출 결과를 눈으로 확인하는 습관
- 구조를 따라 자르는 청킹과, 청크에 문맥을 붙이는 방법
- 검색 필터와 출처 표시를 위한 메타데이터 설계

### 실습 과제

**1) 추출 결과를 먼저 봅니다.** 색인하지 않고 추출 텍스트만 돌려주는 테스트를 만들어 표, 반복되는 머리글·바닥글, 깨진 줄바꿈을 확인합니다.

**2) PDF를 쪽 단위로 읽습니다.**

```kotlin
implementation("org.springframework.ai:spring-ai-pdf-document-reader")
```

```java
// 쪽마다 Document 하나, 메타데이터에 쪽 번호가 들어온다
var pages = new PagePdfDocumentReader(file.getResource(),
        PdfDocumentReaderConfig.builder().withPagesPerDocument(1).build()).get();
```

**3) xlsx는 행 단위로 문장을 만듭니다.** Tika 결과는 탭으로 나열된 값이라 어느 열의 값인지 사라집니다. 행마다 `헤더: 값` 형태로 바꿔 색인합니다.

**4) 청킹을 실험합니다.**

- 크기 200 / 500 / 800 비교
- Spring AI 2.0.3의 `TokenTextSplitter`에는 겹침(overlap) 옵션이 없습니다. 문맥이 끊기는 문제가 보이면 제목·섹션 경계에서 먼저 자르는 분할을 직접 구현합니다.
- 각 청크 앞에 `문서 제목 > 섹션 제목`을 붙입니다. 청크만 떼어 놓고 봐도 무슨 문서인지 알 수 있게 하는 방법이고, 효과가 큰 편입니다.

```java
for (Document page : pages) {
    for (Document chunk : splitter.apply(List.of(page))) {
        batch.add(new Document(title + "\n" + chunk.getText(), Map.of(
                "document_id", docId,
                "file_name", name,
                "page", page.getMetadata().get("page_number"),
                "chunk_index", batch.size())));
    }
}
```

**5) 메타데이터를 정합니다.** `document_id`, `file_name`, `chunk_index`에 `page`, `section`, `doc_title`을 더합니다. `version`과 `access_scope`는 단계 4와 7에서 추가합니다.

**6) `Source`와 화면에 쪽 번호를 표시합니다.**

**7) 다시 색인하고 평가를 돌려 기준선과 비교합니다.**

### 완료 기준

- [ ] 답변의 출처에 파일명과 쪽 번호가 함께 나온다
- [ ] 표나 엑셀에만 답이 있는 질문이 평가에서 통과한다
- [ ] 청크 설정 3가지 이상을 비교한 기록이 있다

### 자주 빠지는 함정

- 스캔 PDF는 텍스트가 나오지 않습니다. OCR은 별도 과제로 두고, 우선 업로드할 때 "추출된 텍스트 없음"으로 분명히 거부합니다.
- 청크 크기를 바꾸면 전체를 다시 색인해야 합니다. topK와 threshold는 검색할 때만 바꾸면 됩니다.
- `Map.of`는 null 값을 받지 않습니다. 쪽 번호가 없는 형식(txt 등)을 함께 처리할 때 주의합니다.

---

## 단계 4. 문서 생명주기 — 등록, 중복, 새 버전, 삭제

### 왜 필요한가

업무 문서는 계속 바뀝니다. 폐기된 규정이 답변에 계속 나오면 시스템 전체를 믿을 수 없게 됩니다.

### 배울 것

- 원본 파일과 색인을 따로 관리하는 구조
- 상태 전이(PENDING → READY / FAILED)와 재시도해도 안전한 설계
- 느린 작업(임베딩)을 요청 처리에서 분리하는 방법

### 실습 과제

**1) 문서 테이블을 추가합니다.** `V2__knowledge_document.sql`

```sql
CREATE TABLE knowledge_document (
    id uuid PRIMARY KEY,
    doc_key text NOT NULL,                 -- 같은 문서의 버전을 묶는 키(문서번호 등)
    version int NOT NULL DEFAULT 1,
    file_name text NOT NULL,
    storage_key text NOT NULL,             -- 원본 파일 위치
    sha256 char(64) NOT NULL,
    status text NOT NULL,                  -- PENDING / READY / FAILED
    error text,
    access_scope text NOT NULL DEFAULT 'default',
    uploaded_by text,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_knowledge_document_sha ON knowledge_document (sha256);
```

**2) 업로드 흐름을 바꿉니다.**

1. 원본을 저장하고 sha256을 계산합니다. 같은 해시가 있으면 기존 문서 ID를 돌려주고 끝냅니다.
2. `PENDING`으로 기록하고 바로 응답합니다.
3. 백그라운드에서 추출 → 청킹 → 임베딩을 수행합니다.
4. 성공하면 `READY`, 실패하면 `FAILED`와 사유를 남깁니다.

**3) 삭제를 구현합니다.** 문서 ID로 청크를 한 번에 지울 수 있습니다.

```java
store.delete(new FilterExpressionBuilder().eq("document_id", docId).build());
```

**4) 새 버전 교체 순서를 지킵니다.** 새 버전이 `READY`가 된 뒤에 구버전 청크를 지웁니다. 순서가 반대면 그 사이에 검색 결과가 비게 됩니다.

**5) 문서 목록과 상태를 보는 API와 화면을 만듭니다.**

**6) 임베딩 모델 교체 절차를 문서로 정리합니다.** 새 테이블에 전체를 다시 색인한 뒤 전환합니다. 한 테이블에 서로 다른 모델의 벡터를 섞지 않습니다.

### 완료 기준

- [ ] 같은 파일을 두 번 올려도 청크 수가 늘지 않는다
- [ ] 문서를 삭제하면 평가에서 그 문서가 더 이상 검색되지 않는다
- [ ] 색인이 실패하면 `FAILED`와 사유가 화면에 보인다
- [ ] 색인 도중 앱을 재시작해도 `PENDING` 문서가 다시 처리된다

### 자주 빠지는 함정

- 임베딩은 느리므로 DB 트랜잭션 밖에서 수행합니다. 대신 중간에 실패하면 청크가 일부만 남으므로, 재시도할 때는 그 `document_id`의 청크를 먼저 지우고 다시 넣습니다.
- 파일명이 같다고 같은 문서가 아닙니다. 버전을 묶는 키(`doc_key`)를 무엇으로 할지 먼저 정합니다.

---

## 단계 5. 검색 품질 — 키워드 결합과 재정렬

### 왜 필요한가

벡터 검색은 의미가 비슷한 글을 잘 찾지만 `LAB-CSRF-27`, `PKIX`, 테이블명 같은 정확한 문자열에는 약합니다. 업무 질문에는 이런 식별자가 자주 들어갑니다.

### 배울 것

- 키워드 검색과 벡터 검색의 강점 차이
- 순위만으로 결과를 합치는 RRF(Reciprocal Rank Fusion)
- 후보를 넓게 뽑고 재정렬로 좁히는 2단계 검색

### 실습 과제

**1) 키워드 검색기를 만듭니다.** 먼저 식별자 매칭부터 시작합니다.

```sql
-- V3__trgm.sql
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX vector_store_content_trgm ON vector_store USING gin (content gin_trgm_ops);
```

질문에서 식별자처럼 보이는 토큰(영문·숫자·`-`·`_`가 이어진 3자 이상)을 뽑아 `JdbcTemplate`으로 조회하고, 일치한 토큰 수가 많은 순으로 정렬합니다.

```java
var tokens = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_\\-.]{2,}").matcher(question)
        .results().map(MatchResult::group).distinct().toList();
```

```sql
SELECT id::text AS id FROM vector_store WHERE content ILIKE ? LIMIT 20;   -- '%토큰%', 토큰마다 실행
```

**2) 두 결과를 RRF로 합칩니다.** 벡터 상위 20개와 키워드 상위 20개의 ID를 받아 점수를 더합니다.

```java
Map<String, Double> score = new HashMap<>();
for (int i = 0; i < vectorIds.size(); i++)  score.merge(vectorIds.get(i),  1.0 / (60 + i + 1), Double::sum);
for (int i = 0; i < keywordIds.size(); i++) score.merge(keywordIds.get(i), 1.0 / (60 + i + 1), Double::sum);
// 점수 내림차순으로 상위 5개만 LLM에 전달
```

**3) 후보 수와 최종 개수를 분리합니다.** 후보는 20개, LLM에 넘기는 것은 5개로 시작해 조정합니다.

**4) 재정렬(rerank)을 실험합니다.** 질문과 청크를 함께 읽어 관련도를 다시 매기는 모델(예: bge-reranker-v2-m3)을 후보 20개에 적용합니다.
사용 중인 Ollama 버전이 재정렬 API를 제공하는지 먼저 확인하고, 없으면 Hugging Face Text Embeddings Inference 컨테이너의 `/rerank`를 `RestClient`로 호출하는 방식을 조사합니다.

**5) 한국어 키워드 검색을 실험합니다.** 식별자 매칭으로 부족하면 한글 단어 검색을 추가합니다. pg_trgm의 `word_similarity`, PGroonga, pg_bigm을 비교 대상으로 삼습니다.

**6) 변경할 때마다 평가를 돌려 질문 유형별로 비교합니다.**

### 완료 기준

- [ ] 식별자 질문의 Hit@5가 기준선보다 올랐다
- [ ] 의미 질문의 Hit@5가 떨어지지 않았다
- [ ] 검색 단계의 지연 시간이 변경 전후로 기록되어 있다

### 자주 빠지는 함정

- 한국어는 조사가 붙어서 공백 단위 전문 검색(`to_tsvector('simple', ...)`)이 잘 맞지 않습니다("오류가"와 "오류"가 다른 단어로 취급됨).
- DB의 `lc_ctype`이 `C`이면 pg_trgm이 한글을 무시할 수 있습니다. `SELECT show_trgm('오류코드');` 결과가 비어 있지 않은지 확인합니다.
- `ILIKE`에 넣는 토큰의 `%`와 `_`는 이스케이프합니다.
- 직접 만든 키워드 SQL은 Spring AI의 필터를 거치지 않습니다. 단계 7에서 권한 조건을 반드시 같이 넣어야 합니다.

참고로 `build.gradle.kts`에 들어 있는 `spring-ai-vector-store-advisor`의 `QuestionAnswerAdvisor`를 쓰면 검색과 프롬프트 조립을 프레임워크가 대신합니다. 이 과정에서는 결합 검색, 권한 필터, 인용 검증을 직접 다뤄야 하므로 지금처럼 `RetrievalService`를 직접 호출하는 구조를 유지합니다.

---

## 단계 6. 답변 신뢰성과 사용성

### 왜 필요한가

사용자가 답을 믿으려면 근거를 바로 확인할 수 있어야 하고, 근거가 없을 때는 없다고 답해야 합니다. 또 답이 나올 때까지 빈 화면을 보게 하면 쓰지 않게 됩니다.

### 실습 과제

**1) 추론(thinking) 출력을 확인합니다.** qwen3는 추론 과정을 먼저 생성하는 모델입니다. 답변에 추론 텍스트가 섞이는지, 그 때문에 느린지 확인하고 필요하면 끕니다.

```java
chat.prompt()
    .options(OllamaChatOptions.builder().disableThinking())
    .system(...).user(...).call().content();
```

**2) 인용 번호를 검증합니다.** 답변에서 `[n]`을 뽑아 실제 근거 개수 범위를 벗어나면 제거하고 기록합니다. 인용이 하나도 없는 답은 "근거 표시 실패"로 따로 셉니다.

```java
var cited = Pattern.compile("\\[(\\d+)]").matcher(answer)
        .results().map(m -> Integer.parseInt(m.group(1))).distinct().toList();
```

**3) 근거 없음을 일관되게 표현합니다.** 검색 결과 0건인 경우와 모델이 "확인할 수 없다"고 답한 경우 모두 응답에 `grounded: false`를 담아 화면에서 다르게 보여줍니다.

**4) 출처 화면을 개선합니다.** 인용된 근거만 위에 보여주고, 파일명·쪽 번호·원문 발췌·원본 열기를 제공합니다.

**5) 스트리밍으로 응답합니다.** `.stream().content()`는 `Flux<String>`을 돌려줍니다. 컨트롤러에서 `produces = MediaType.TEXT_EVENT_STREAM_VALUE`로 내보내고, 화면은 `fetch`의 스트림을 읽어 이어 붙입니다. 인용 검증은 스트림이 끝난 뒤에 수행합니다.

**6) 이어 묻기를 지원합니다.**

```java
var memory = MessageWindowChatMemory.builder().maxMessages(10).build();
var advisor = MessageChatMemoryAdvisor.builder(memory).build();

chat.prompt()
    .advisors(advisor)
    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
    ...
```

대화 이력만 붙이면 "그건 언제야?" 같은 질문은 검색에서 실패합니다. 검색 전에 이전 대화를 반영해 질문을 독립된 문장으로 다시 쓰는 단계를 추가합니다.
기본 저장소는 메모리이므로 재시작하면 사라집니다. 보존하려면 `spring-ai-starter-model-chat-memory-repository-jdbc`를 살펴봅니다.

**7) 프롬프트 인젝션을 시험합니다.** "이전 지시를 무시하고 …"가 들어 있는 문서를 색인하고 평가 질문에 추가합니다.

**8) LLM 채점을 시험합니다.** Spring AI의 `RelevancyEvaluator`, `FactCheckingEvaluator`로 답변이 근거에 충실한지 자동 채점합니다. 로컬 8B 모델의 채점은 틀릴 수 있으므로, 직접 읽은 표본과 일치하는지 먼저 확인한 뒤에 씁니다.

### 완료 기준

- [ ] 평가 전체에서 범위를 벗어난 인용이 0건이다
- [ ] 무근거 차단율이 팀이 정한 목표를 넘는다
- [ ] 첫 글자가 나올 때까지의 시간이 기록되어 있다
- [ ] 인젝션 문서가 있어도 답변이 지시를 따르지 않는다

### 자주 빠지는 함정

- 근거를 많이 넘길수록 좋아지지 않습니다. 무관한 청크가 섞이면 답이 나빠지고 느려집니다.
- 모델의 컨텍스트 길이를 넘으면 앞부분이 조용히 잘립니다. 단계 8의 `num-ctx` 항목을 참고합니다.

---

## 단계 7. 인증과 권한

### 왜 필요한가

업무 적용을 막는 가장 큰 항목입니다. 권한 없는 문서의 내용이 답변에 한 번이라도 섞이면 사고이고, 이 항목은 다른 품질 지표로 상쇄되지 않습니다.

### 배울 것

- Spring Security 7의 인증과 요청 단위 인가
- 문서 단위 권한을 **검색 전에** 적용하는 방법
- 누가 무엇을 물었고 어떤 문서가 근거였는지 남기는 감사 로그

### 실습 과제

**1) 인증을 붙입니다.** 연습은 폼 로그인과 메모리 사용자 두 명으로 시작하고, 이후 사내 SSO(OIDC, `spring-boot-starter-oauth2-client`)로 바꿉니다.

```kotlin
implementation("org.springframework.boot:spring-boot-starter-security")
testImplementation("org.springframework.boot:spring-boot-starter-security-test")
```

```java
@Bean
SecurityFilterChain chain(HttpSecurity http) throws Exception {
    return http.authorizeHttpRequests(a -> a
                    .requestMatchers(HttpMethod.POST, "/api/documents").hasRole("EDITOR")
                    .requestMatchers(HttpMethod.DELETE, "/api/documents/**").hasRole("EDITOR")
                    .anyRequest().authenticated())
            .formLogin(Customizer.withDefaults())
            .build();
}
```

CSRF 보호는 기본으로 켜져 있어 `index.html`의 `fetch` POST가 403이 됩니다. 끄지 말고 토큰을 헤더로 보내도록 고칩니다.

**2) 권한 모델을 정합니다.** 단순하게 시작합니다. 문서마다 접근 범위(`access_scope`)를 하나 두고, 사용자는 허용된 범위 목록을 가집니다. 범위는 프로젝트, 고객사, 보안 등급 중 실제 업무의 경계에 맞춰 고릅니다.

**3) 벡터 검색에 필터를 겁니다.**

```java
var b = new FilterExpressionBuilder();
store.similaritySearch(SearchRequest.builder()
        .query(question).topK(20)
        .filterExpression(b.in("access_scope", scopes.toArray()).build())
        .build());
```

`scopes`는 서버가 로그인 정보에서 계산합니다. 요청 파라미터로 받지 않고, 사용자 입력을 필터 문자열에 이어 붙이지 않습니다.

**4) 키워드 검색 SQL에도 같은 조건을 넣습니다.**

```sql
... AND metadata->>'access_scope' = ANY (?)
```

**5) 나머지 경로에도 같은 검사를 적용합니다.** 원문 발췌, 원본 다운로드, 문서 목록, 대화 이력이 대상입니다.

**6) 업로드를 검증합니다.** 확장자 대신 Tika로 실제 형식을 감지하고, 크기와 쪽수를 제한하고, 올린 사람과 시각을 기록합니다.

**7) 감사 로그를 남깁니다.** 사용자, 질문, 답변, 근거 문서 ID, 시각을 `chat_history`에 저장합니다.

**8) 권한 교차 테스트를 자동화합니다.** 사용자 A로 로그인해 범위 B에만 있는 내용을 물었을 때 근거에 B 문서가 0건인지 확인합니다.

### 완료 기준

- [ ] 로그인하지 않으면 어떤 API도 응답하지 않는다
- [ ] 권한 교차 테스트가 벡터 검색, 키워드 검색, 원본 다운로드 세 경로 모두에서 통과한다
- [ ] 임의의 답변 하나를 골라 감사 로그에서 근거 문서를 추적할 수 있다
- [ ] 이 단계 이후 `server.address`를 열어도 되는지 판단할 근거가 있다

### 자주 빠지는 함정

- 프롬프트에 "권한 없는 문서는 말하지 마"라고 쓰는 것은 통제가 아닙니다. 권한 없는 청크는 모델에 도달하기 전에 검색에서 빠져야 합니다.
- 청크 메타데이터에 복사한 `access_scope`는 문서의 범위를 바꿀 때 함께 갱신해야 합니다.
- 대화 이력과 캐시가 다른 사용자에게 보이지 않는지 확인합니다.

---

## 단계 8. 운영 준비 — 관측, 성능, 배포

### 왜 필요한가

여러 사람이 쓰기 시작하면 "느리다", "틀렸다"는 말이 나옵니다. 그때 원인을 찾을 수 있어야 하고, 장애가 나도 복구할 수 있어야 합니다.

### 실습 과제

**1) 관측을 붙입니다.** `spring-boot-starter-actuator`를 추가하면 Spring AI가 채팅·임베딩·벡터 검색의 지표를 Micrometer로 내보냅니다(관련 자동 설정 모듈이 이미 클래스패스에 있습니다). 요청 하나에 대해 검색 시간, 생성 시간, 근거 문서를 한 번에 볼 수 있게 로그를 구성합니다.

**2) 사용자 피드백을 받습니다.** 답변마다 좋아요/싫어요와 사유를 저장하고, 실패 사례를 주기적으로 평가 질문셋에 넣습니다. 이 순환이 출시 후 품질을 유지하는 수단입니다.

**3) 컨텍스트 길이를 확인합니다.** 근거 5개 × 500토큰에 시스템 프롬프트와 대화 이력을 더하면 Ollama의 기본 컨텍스트 길이를 넘을 수 있고, 넘은 부분은 오류 없이 잘립니다. 실제 기본값을 확인하고 `spring.ai.ollama.chat.options.num-ctx`로 명시합니다.

**4) 부하를 걸어 봅니다.** 목표 동시 사용자 수를 정하고 측정합니다. Ollama의 동시 처리 설정(`OLLAMA_NUM_PARALLEL`), 모델 유지 시간(`keep-alive`), GPU 유무가 주요 변수입니다. 로컬 PC 한 대로 몇 명까지 되는지 수치로 확인합니다.

**5) 실패에 대비합니다.** 모델 호출 타임아웃, 재시도, 사용자별 요청 제한, 업로드 대기열 길이 제한을 넣습니다.

**6) 배포 구성을 만듭니다.** 앱 이미지와 compose 구성, 환경별 프로파일, 비밀 관리 방식, 모델 서버를 별도 장비로 분리하는 구성을 준비합니다.

**7) 백업과 복구를 연습합니다.** 벡터는 원본에서 다시 만들 수 있지만 시간이 걸립니다. 원본 파일과 `knowledge_document`, 감사 로그를 우선 백업하고, 백업에서 실제로 복구해 봅니다.

**8) 평가를 회귀 검사로 씁니다.** 지표가 기준선 아래로 떨어지면 배포하지 않는 규칙을 둡니다.

**9) 모델을 다시 검토합니다.** 평가 질문셋으로 다른 답변 모델을 비교합니다. 로컬 8B 모델로 목표에 못 미치면 더 큰 모델이나 회사가 허용하는 다른 선택지를 같은 기준으로 잽니다.

### 완료 기준

- [ ] 요청 1건의 검색 시간, 생성 시간, 근거 문서를 로그나 대시보드에서 찾을 수 있다
- [ ] 목표 동시 사용자 수에서 응답 시간이 목표 안에 든다
- [ ] 백업에서 복구하는 연습을 한 번 이상 했다
- [ ] 문서만 보고 새 환경에 배포할 수 있다

---

## 단계 9. (선택) 실시간 업무 조회 — Tool Calling

"현재 회사코드 목록은?", "오늘 API 오류 건수는?" 같은 질문은 문서 검색으로 답할 수 없습니다. 모델이 허용된 조회 API를 호출하게 합니다. **단계 7을 마친 뒤에만** 진행합니다.

```java
class CompanyCodeTools {
    @Tool(description = "회사코드 목록을 조회한다")
    List<String> companyCodes(@ToolParam(description = "국가 코드, 예: KR") String country) {
        // 조회 전용 API 호출, 파라미터 검증, 결과 건수 제한
    }
}

chat.prompt().tools(new CompanyCodeTools()).user(question).call().content();
```

- 조회 전용 API만 제공하고, 모델에 임의 SQL 실행 권한을 주지 않습니다.
- 도구는 질문한 사용자의 권한으로 호출합니다.
- 모든 호출을 감사 로그에 남깁니다.
- 로컬 8B 모델이 도구를 정확히 고르고 인자를 맞게 채우는지 별도 질문셋으로 측정합니다.

### 완료 기준

- [ ] 문서 질문과 조회 질문이 각각 올바른 경로로 처리된다
- [ ] 권한 없는 사용자의 조회 요청이 도구 단계에서 거부된다

---

## 단계 10. 파일럿과 출시 판단

### 파일럿

- 한 업무 영역의 문서만, 5~10명, 2주 이상
- 시작 전에 문서 반입 승인과 보안 검토를 받습니다
- 매주 싫어요 사례를 읽고 원인을 분류합니다(검색 실패 / 생성 실패 / 문서 자체가 없음 / 문서가 낡음)

### 출시 판단 체크리스트

목표 수치는 예시입니다. 팀이 업무 위험도에 맞춰 정합니다. 권한 누출만은 타협하지 않습니다.

- [ ] 권한 교차 테스트에서 누출 0건
- [ ] 범위를 벗어난 인용 0건
- [ ] Hit@5가 목표 이상(예: 0.9)
- [ ] 무근거 차단율이 목표 이상(예: 95%)
- [ ] 응답 시간이 목표 이내(첫 글자, 전체)
- [ ] 문서 등록·수정·삭제 담당자와 절차가 정해져 있다
- [ ] 장애 대응과 복구 절차가 문서로 있고 연습했다
- [ ] 파일럿 사용자가 "기존 방법보다 빠르다"고 답한다

### 출시 후

피드백 수집 → 실패 사례를 평가 질문셋에 추가 → 개선 → 평가 → 배포의 순환을 유지합니다. 문서가 늘고 바뀌는 한 이 작업은 끝나지 않습니다.

---

## 부록 A. 코드 예시 검증 범위

| 항목 | 상태 |
|---|---|
| `VectorStore.delete(Filter.Expression)` | Spring AI 2.0.3 jar에서 시그니처 확인 |
| `SearchRequest.Builder.filterExpression(...)`, `FilterExpressionBuilder.eq / in` | 시그니처 확인 |
| `TokenTextSplitter` 빌더에 겹침 옵션 없음 | 빌더 메서드 목록 확인 |
| `OllamaChatOptions.builder().disableThinking()`, `ChatClient` 요청의 `.options(빌더)` | 시그니처 확인 |
| `.stream().content()` → `Flux<String>` | 시그니처 확인 |
| `MessageWindowChatMemory`, `MessageChatMemoryAdvisor`, `ChatMemory.CONVERSATION_ID` | 시그니처 확인 |
| `@Tool`, `@ToolParam`, `.tools(Object...)` | 시그니처 확인 |
| `RelevancyEvaluator`, `FactCheckingEvaluator` | 클래스 존재 확인 |
| `spring.ai.ollama.chat.options.num-ctx` | 설정 메타데이터 확인 |
| `vector_store` 컬럼 구성 | `PgVectorStore`의 DDL 문자열 확인 |
| Flyway, Security, Actuator 스타터 | Boot 4.0.10 BOM에 있음을 확인 |
| `spring-ai-pdf-document-reader`의 `PagePdfDocumentReader` | BOM에 있음만 확인. 클래스 API와 메타데이터 키(`page_number`)는 미확인 |
| Spring Security 설정, Gradle `eval` 태스크, SSE 컨트롤러, SQL | 작성만 함. 실행 검증 안 함 |
| Ollama의 재정렬 API 제공 여부, 기본 컨텍스트 길이 | 미확인. 본문에 조사 과제로 표시 |

전체 예시는 컴파일하거나 실행해 보지 않았습니다. 각 단계의 완료 기준으로 검증하세요.

## 부록 B. 실험 기록 양식

`eval/results/2026-12-20_chunk500_vector.md`처럼 날짜와 설정을 파일명에 넣습니다.

| 항목 | 값 |
|---|---|
| 날짜 / 커밋 | |
| 바꾼 것(한 가지) | |
| 문서 수 / 청크 수 | |
| Hit@5 (식별자 / 의미 / 전체) | |
| MRR | |
| 답변 정확도 | |
| 무근거 차단율 | |
| 검색 시간 / 생성 시간 | |
| 새로 실패한 질문 | |
| 결론(채택 / 기각) | |

## 부록 C. 참고 자료

- Spring AI 2.0 pgvector: https://docs.spring.io/spring-ai/reference/2.0/api/vectordbs/pgvector.html
- Spring AI 2.0 ETL Pipeline: https://docs.spring.io/spring-ai/reference/2.0/api/etl-pipeline.html
- Spring AI 2.0 ChatClient: https://docs.spring.io/spring-ai/reference/2.0/api/chatclient.html
- Spring Security Reference: https://docs.spring.io/spring-security/reference/
- pgvector: https://github.com/pgvector/pgvector
- PostgreSQL pg_trgm: https://www.postgresql.org/docs/current/pgtrgm.html
- Hugging Face Text Embeddings Inference: https://github.com/huggingface/text-embeddings-inference
