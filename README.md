# CodeSentry AI

![CI](https://github.com/tanmay678/codesentry-ai/actions/workflows/ci.yaml/badge.svg)

A self-hosted code review tool. You paste in some code, and it checks it two ways: a set of fast regex rules for common security problems (SQL injection, hardcoded secrets, command injection, weak crypto and so on), and a review from an LLM that runs on your own machine through Ollama. The two sets of findings are merged into one report with a score out of 100.

The point of running the model yourself is that the code never leaves your network. Nothing is sent to OpenAI or any other outside API.

I first wrote this as a Spring Boot app. Later I containerised it, added a CI pipeline that scans and signs the image, and deployed it with its own LLM as a tenant on my [multi-tenant Kubernetes platform](https://github.com/tanmay678/multi-tenant-k8s-platform).

## How it works

```
Browser (HTML/CSS/JS)
      |  REST + JWT
      v
Spring Boot API ──> SecurityScanService   regex rules, instant
      |         └─> LLMService            Ollama on the same network
      v
merge findings, score 0-100, save to SQLite
```

If the LLM is down or returns something unreadable, the review still comes back with the static findings instead of failing. Every finding is tagged with which engine found it (STATIC or LLM).

## Stack

- Java 17, Spring Boot 3.5 (Web, Security, Data JPA, Actuator)
- SQLite through Hibernate
- JWT authentication, BCrypt password hashing
- Ollama (default model `qwen2.5-coder:1.5b`) or any OpenAI-compatible server such as vLLM
- Plain HTML, CSS and JavaScript for the UI
- Docker, GitHub Actions, Trivy, cosign, Kubernetes, Argo CD, Prometheus

## Run it with Docker

The easiest way. You only need Docker.

```bash
docker compose up --build
```

The first start downloads the Ollama image and the model, about 2 GB in total. Then open http://localhost:8080, create an account and go to **New Review**. The badge at the top of that page goes green once the model is ready.

## Run it from source

You need Java 17, Maven and Ollama.

```bash
ollama pull qwen2.5-coder:1.5b
mvn spring-boot:run
```

Everything can be changed with environment variables:

| Variable | Default |
|---|---|
| `LLM_PROVIDER` | `ollama` (or `openai-compatible`) |
| `LLM_BASE_URL` | `http://localhost:11434` |
| `LLM_MODEL` | `qwen2.5-coder:1.5b` |
| `LLM_TIMEOUT_SECONDS` | `180` |
| `LLM_NUM_CTX` | `8192` |
| `JWT_SECRET` | a dev-only value; always set your own |
| `DB_PATH` | `./data/codereview.db` |

## The pipeline

Every push runs `.github/workflows/ci.yaml`:

1. Builds the app and runs the tests (unit tests for the rule engine, plus a smoke test that starts the whole app and checks the health endpoints, metrics and login).
2. Builds the Docker image and scans it with Trivy. The build fails on any critical vulnerability that has a fix available.

When I push a version tag (`git tag v1.0.0 && git push --tags`), it also:

3. Pushes the image to GitHub Container Registry with an SBOM and build provenance attached.
4. Signs the image with cosign, using GitHub's identity instead of a stored key.

Anyone can check the signature:

```bash
cosign verify ghcr.io/tanmay678/codesentry-ai:v1.0.0 \
  --certificate-identity-regexp 'https://github.com/tanmay678/codesentry-ai/' \
  --certificate-oidc-issuer https://token.actions.githubusercontent.com
```

## Running on Kubernetes

The manifests live in the platform repo under `tenants/overlays/codesentry`. Argo CD deploys it like any other tenant, with a few differences because it's a real AI workload:

- Ollama runs as its own Deployment with a volume for the model, and a post-sync Job downloads the model.
- Both containers run as non-root with read-only filesystems, so they pass Pod Security "restricted".
- The network is deny-all except traffic inside the namespace, DNS, Prometheus scraping, and HTTPS out from Ollama (to download the model).
- The JWT key is a Kubernetes Secret created by the platform's bootstrap script. It's mounted as a file and never stored in Git.
- Prometheus scrapes `/actuator/prometheus`, and a Grafana dashboard shows reviews, findings by severity, LLM success rate and latency.

## Metrics

On top of the standard Spring Boot metrics, the app records:

| Metric | What it counts |
|---|---|
| `codesentry_reviews_total{llm}` | Reviews, split by whether the LLM part worked |
| `codesentry_findings_total{severity,source}` | Findings by severity and engine |
| `codesentry_llm_duration_seconds` | How long the LLM took (histogram) |
| `codesentry_review_score` | Distribution of review scores |

## Results

I deployed v1.0.0 on my Kubernetes platform with `qwen2.5-coder:1.5b` running on CPU, and reviewed four deliberately vulnerable files in Java, Python and JavaScript.

![Grafana dashboard for CodeSentry](docs/images/grafana-codesentry.png)

| What | Result |
|---|---|
| CI pipeline | 12 tests pass, image scanned clean of fixable critical CVEs, signed with cosign |
| LLM review time | about 30 s at p95 on CPU, after the model is loaded |
| Java sample (SQL injection, hardcoded password, command injection) | All 3 caught by the static rules. The LLM also caught 2 of them, mislabelled the third as "insecure deserialization", and added one false positive |
| Python sample (several planted issues) | 11 findings: hardcoded secrets, pickle and unsafe YAML loading, weak hashing, command injection and more |
| JavaScript sample | The LLM output couldn't be used, so the app fell back to static rules only, as designed, and still caught the `innerHTML` XSS |

![Java review: static rules and LLM findings side by side](docs/images/review-java-findings.png)

![Python review findings](docs/images/review-python-findings.png)

![JavaScript review falling back to static analysis](docs/images/review-js-static-fallback.png)

What I learned from running it:

- **The two engines really do cover for each other.** The regex rules never missed what they were written for, but they only know about 10 patterns. The model understood context but, at 1.5B parameters, got categories wrong and invented one issue.
- **The fallback matters.** One review out of four got nothing usable from the model, and the user still got a report instead of an error.
- **A dashboard bug I found:** Grafana showed a 100% LLM success rate even after that failed review. Prometheus can't count the first increment of a brand-new counter series, and the "failure" series didn't exist until the first failure. The fix is to register both counters at zero when the app starts.
- **Duplicates:** when both engines find the same issue on the same line, it's listed twice. Merging by line and category would make reports cleaner.

Sample PDF reports exported from the app are in [`docs/reports/`](docs/reports/).

## Things I fixed along the way

- **Long files were being cut off.** Ollama's default context window is 2048 tokens, so anything longer was silently truncated before the model saw it. The app now sets `num_ctx` (8192 by default).
- **The model sometimes returned prose instead of JSON**, which made parsing fail and dropped the LLM findings. The app now uses Ollama's JSON mode.
- **Saving a review failed with `UNIQUE constraint failed: review_results.submission_id`.** Hibernate was inserting the result twice because of the order the two sides of the relationship were saved in. Saving the owning side first fixed it.
- **Requests failed with a blank 403 page.** Spring Security had no entry point configured for unauthenticated API calls. It now returns a proper 401 with a JSON message.

- **The first image scan failed.** Trivy found critical CVEs in the libraries Spring Boot 3.3.2 shipped with: eight in Tomcat (including CVE-2025-24813, a possible remote code execution), two in Spring Security and one in Spring MVC. I upgraded to Spring Boot 3.5.16 and pinned Tomcat to 10.1.61. The two remaining Spring MVC ones (CVE-2026-47884 and CVE-2026-47890) only affect apps that render XSLT views or stream view fragments over Server-Sent Events, which this app never does, and their only open-source fix is in Spring Boot 4. I recorded both in `.trivyignore` with the reason and an expiry date instead of turning the scan off.

## Limitations

- Reviews run synchronously, so a slow model holds the request open. A queue with status polling would be better.
- SQLite means a single replica. PostgreSQL would allow running several.
- A 1.5B model running on a CPU misses things a bigger model would catch. The regex rules are there partly to cover for that.
- CORS is wide open for local development.
- Counters for LLM failures only appear after the first failure, so the success-rate panel can read 100% too early (see Results).
- Spring Boot 3.5 is past its open-source support window. Moving to Spring Boot 4 is the next upgrade.

## Project layout

```
src/main/java/com/aireview/platform/
  config/       LLM settings, HTTP client, Spring Security
  controller/   REST API and error handling
  service/      LLMService, SecurityScanService, CodeAnalysisService, UserService
  security/     JWT creation and the request filter
  entity/       User, CodeSubmission, ReviewResult, Vulnerability
src/main/resources/
  application.yml
  static/       the web pages
src/test/       rule engine tests and the application smoke test
Dockerfile, docker-compose.yml, .github/workflows/ci.yaml
```
