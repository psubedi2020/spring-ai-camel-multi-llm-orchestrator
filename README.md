# LLM Orchestrator | Java 21 + Camel 4.24 + Spring Boot 4.2 + Angular 21

Uses most secure Apache Camel library; Enhances one response from LLM to another LLM (i.e. double checks)
increases response precision. Then responds to user.  Camel used for orchestrating.

Alos uses Java 21 that is needed to run most secure Apache Camel library as of date (Dec 2026).

- Java 21 (Java 25 also supported; code targets Java 21), Maven 3.9+, Node.js 22.12+ in the 22.x line, npm.
- Access to Maven Central and npm registry for the first dependency install.
- Optional Ollama for local models or API credentials for remote providers.




![Quick Demo Notes](docs/executionInstructs.png)




## Start in mock mode (no fees)

Open two terminals from the extracted project root:

```powershell
# Terminal 1
cd backend
mvn spring-boot:run
```

```powershell
# Terminal 2
cd frontend
npm install
npm start
```

Browse http://localhost:4200. Enter a prompt and click **Run pipeline**. Angular's development proxy sends `/api/chat` to `127.0.0.1:8080`. Both answer panels will contain clearly labeled simulated responses. No provider HTTP requests happen in mock mode.

## Actual model calls without per-request API fees (Ollama)

Install Ollama from https://ollama.com/ and start the service (if not already running).

```powershell
ollama pull llama3.2:3b
ollama pull qwen2.5:3b
# In the backend terminal, stop the running app and restart:
$env:LLM_MODE='live'
$env:LLM1_URL='http://localhost:11434/v1/chat/completions'
$env:LLM1_MODEL='llama3.2:3b'
$env:LLM2_URL='http://localhost:11434/v1/chat/completions'
$env:LLM2_MODEL='qwen2.5:3b'
$env:LLM1_API_KEY=''
$env:LLM2_API_KEY=''
mvn spring-boot:run
```

Alternatively, from `backend/`: `mvn spring-boot:run '-Dspring-boot.run.arguments=--spring.config.additional-location=file:../config/application-local.example.yml'`.

These are small example models; select other installed model IDs if desired. Hardware and electricity costs still apply. Local models may take longer on a CPU; adjust `LLM_TIMEOUT_SECONDS` as needed (up to 600 seconds per stage).

## Cloud or mixed providers

Configure each stage independently in `backend/src/main/resources/application.yml` using environment variables, or copy `config/application-cloud.example.yml` to `config/application.local.yml` and customize the URLs and model IDs. The API endpoint must implement the OpenAI-compatible **Chat Completions** format: `POST` with `model`, `messages`, `stream:false`; response `choices[0].message.content` must be a string. This starter does not implement Responses API, Anthropic native Messages API, or Gemini native API. An OpenAI-compatible gateway may work if it implements this contract.

Windows PowerShell example (set keys in the environment securely, not in source):

```powershell
$env:LLM_MODE='live'
$env:LLM1_URL='https://api.openai.com/v1/chat/completions'
$env:LLM1_MODEL='gpt-4.1-mini'
$env:LLM2_URL='https://api.openai.com/v1/chat/completions'
$env:LLM2_MODEL='chat-latest'
# Set LLM1_API_KEY and LLM2_API_KEY in your environment before launching.
# Choose API model IDs available to your project and compatible with this endpoint.
mvn spring-boot:run
```

Or load your external config from `backend/`:

```powershell
mvn spring-boot:run '-Dspring-boot.run.arguments=--spring.config.additional-location=file:../config/application.local.yml'
```

For macOS/Linux, use `export LLM_MODE=live` etc. and `mvn spring-boot:run`.

ChatGPT's free consumer UI is not an API endpoint. API pricing and availability are separate; Astra may require a particular paid API model ID or different API contract. Do not copy ChatGPT session cookies or automate the consumer website. Use your provider's supported API. Verify model availability and costs before enabling live mode. The two calls can both incur charges.

| Setting | Purpose |
|---|---|
| `LLM_MODE` | `mock` (default) or `live` |
| `LLM1_URL`, `LLM2_URL` | Full Chat Completions endpoint, HTTPS except local loopback HTTP |
| `LLM1_MODEL`, `LLM2_MODEL` | Provider-specific model IDs |
| `LLM1_API_KEY`, `LLM2_API_KEY` | Optional Bearer auth (required by most cloud providers) |
| `LLM_TIMEOUT_SECONDS` | Per-provider timeout (default 120) |
| `llm.first.system-prompt`, `llm.second.system-prompt` | Override instructions in YAML |

## Camel routing

`ChatController` calls `ProducerTemplate.requestBody("direct:chat", ...)`.

```
POST /api/chat → direct:chat
    store originalPrompt and start time as exchange properties
    → direct:generate → LlmClient (first provider)
    store firstAnswer as an exchange property
    → direct:review → LlmClient (second provider; originalPrompt + firstAnswer)
    → return both answers, model IDs and durations
```

`RouteBuilder` is in `backend/src/main/java/com/example/llm/LlmRouteBuilder.java`. `LlmClient` uses JDK HTTP client, Jackson 3, explicit timeouts and no redirect following. Camel controls the sequence. Automatic retries are disabled to avoid duplicate billable requests. If any stage fails, the API returns a sanitized 502; the first answer is not returned if the second fails (deliberate fail-fast behavior). A model's review is not a guarantee of correctness.

## Test the REST API

```powershell
Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8080/api/chat -ContentType 'application/json' -Body '{"prompt":"Explain Apache Camel RouteBuilder"}'
```

```bash
curl -X POST http://127.0.0.1:8080/api/chat -H 'Content-Type: application/json' -d '{"prompt":"Explain Apache Camel RouteBuilder"}'
```

The response contains `mode`, `first` and `second` objects (`model`, `text`, `elapsedMs`), and overall `elapsedMs`. Blank and oversized prompts are rejected (400). No history or persistence is implemented.

## Build, test and verify vulnerabilities

```powershell
cd backend
mvn clean verify
mvn dependency:tree
# Optional: securely set NVD_API_KEY in the environment for faster NVD updates.
mvn clean verify -Psecurity
```

`-Psecurity` activates OWASP Dependency-Check 13.0.0 at Maven's verify phase, fails at CVSS >= 4.0 (medium/high/critical) and on scanner errors, and writes HTML and JSON reports in `backend/target/`. Check the scanner feed freshness and inspect all findings; never assume a clean report means no vulnerabilities. Without an NVD key the initial scan can be slow or rate-limited. A security scan failure must be investigated, not ignored.

```powershell
cd ../frontend
npm install
npm run build
npm run security
```

The frontend audit fails for moderate and higher advisories, including dev dependencies. The initial `npm install` generates the lockfile; review and commit it, then use `npm ci` in later builds. The GitHub Actions example runs both builds and security gates. Set the optional repository secret `NVD_API_KEY`. Review and pin action revisions before production adoption.

Tests: `ChatFlowTest` verifies mock route and validation; `LiveProviderFlowTest` uses two local fake HTTP endpoints to verify real HTTP request structure, Bearer auth, draft handoff and fail-fast/sanitized errors. No paid APIs are contacted by these tests.

**Verification status:** Source and configuration were statically inspected, but dependencies could not be retrieved in the authoring environment (Maven absent and network unavailable). The Java and Angular builds, integration tests and CVE scans have not been executed. This is a bootstrap, not a certified zero-CVE distribution. Versions are selected from the published Camel 4.24.0 / Spring Boot 4.2.0 baseline; inspect resolved dependencies and update patches after running the scans. The Angular 21.2 ranges select available patch releases at install time.

## Security boundaries

- Local-only binding by default, no browser-supplied provider URL, no redirects, only HTTPS or loopback HTTP, no raw upstream error bodies, no secrets in UI or repo.
- Angular renders answers as text rather than raw HTML. The first answer is untrusted data. The reviewer prompt reduces but cannot eliminate prompt injection; no tools are granted.
- No auth, multi-user isolation, rate limiting, cost quotas, request-body byte limit or full output size cap. Before deployment add authentication/authorization, TLS at ingress, provider egress allowlists, budgets and request/response limits, secret management, monitoring, data-handling policy and SAST/DAST/SCA. Do not expose the app on the public internet as-is. Do not submit sensitive data to a provider without appropriate authorization.

## References

- https://camel.apache.org/releases/release-4.24.0/
- https://camel.apache.org/security/
- https://camel.apache.org/blog/2026/12/camel424-whatsnew/
- https://angular.dev/reference/versions
- https://dependency-check.github.io/DependencyCheck/dependency-check-maven/check-mojo.html
- https://help.openai.com/en/articles/9039756-managing-billing-for-chatgpt-and-the-api-platform
- https://ollama.com/blog/openai-compatibility
