# Understand this project (read before any interview)

You don't need to be able to write the Java from memory. You do need to explain what each part does, why the cloud parts are built the way they are, and what you'd change.

## In one paragraph

CodeSentry reviews code for security problems. It runs two checks: quick regex rules, and a review from an AI model running privately in Ollama, so the code never leaves your network. The results are merged into one report. I packaged it as a container, built a pipeline that tests, scans, signs and publishes the image, and deployed it with its own AI model on my Kubernetes platform, where it is isolated like any other tenant and monitored in Grafana.

## The app, in simple words

| Part | What it does |
|---|---|
| `SecurityScanService` | Checks each line against about 10 regex rules (SQL injection, secrets, weak crypto). Fast, always works, but only catches obvious patterns. |
| `LLMService` | Sends the code with a prompt to Ollama and asks for JSON back. Uses JSON mode and a bigger context window. |
| `CodeAnalysisService` | Runs both, merges the findings, works out a score, saves everything, and records metrics. |
| `PromptBuilder` | Writes the instructions for the model, including the exact JSON format to return. |
| JWT + Spring Security | Login returns a signed token. Every API call must send it. Passwords are hashed with BCrypt. |
| Actuator | Gives Kubernetes `/actuator/health/liveness` and `/readiness`, and Prometheus `/actuator/prometheus`. |

## The cloud parts, in simple words

| Part | What it does | Why |
|---|---|---|
| **Multi-stage Dockerfile** | Stage 1 builds with Maven. Stage 2 copies only the result into a small Java runtime image. | No build tools in production, so a smaller image with fewer vulnerabilities |
| **Spring Boot layers** | Dependencies, loader and app code go in separate image layers | A code change only rebuilds the small top layer, so pushes are fast |
| **Non-root user (10001)** | The app doesn't run as root | If someone breaks in, they don't get root inside the container |
| **docker compose** | Starts Ollama, pulls the model, then starts the app | One command to run everything locally |
| **CI: test** | `mvn verify` runs unit tests and a smoke test of the whole app | Broken code never gets built into an image |
| **CI: Trivy** | Scans the image for known vulnerabilities and fails on fixable criticals | Catches vulnerable base images and libraries |
| **SBOM** | A list of every package inside the image, attached to it | When a new CVE comes out, you can check whether you're affected |
| **Provenance** | A signed record of how and where the image was built | Proves it came from this repo's pipeline |
| **cosign keyless signing** | Signs the image using GitHub's identity, so there's no key to steal | Others can verify the image wasn't tampered with |
| **Version tags** | Images are only published when I tag a release | The cluster runs `v1.0.0`, not "whatever was pushed last" |
| **Ollama Deployment + volume** | The model lives on a persistent volume | It survives restarts instead of downloading again |
| **PostSync Job** | Argo CD runs a Job after each sync that pulls the model | Setup is automatic and repeatable |
| **Startup probe** | Gives Java up to 3 minutes to start | Without it, the liveness probe would kill the slow-starting app |
| **Recreate strategy, 1 replica** | Old pod stops before the new one starts | SQLite and a ReadWriteOnce volume can't be shared by two pods |
| **Secret as a file** | The JWT key is mounted at `/etc/codesentry/secrets`, read through Spring's config tree | Files are safer than environment variables, which leak into logs and crash dumps. Checkov checks for this. |
| **NetworkPolicy exception** | Only Ollama may make HTTPS calls out, to download the model | Least privilege: the app itself can't reach the internet |

## Interview questions

1. **Walk me through it.** Use the paragraph above, then the flow from code submission to report.
2. **Why run your own model instead of calling an API?** Code is sensitive; companies often can't send it outside. Also no per-request cost.
3. **Why two engines?** Regex is fast, explainable and always available but shallow. The LLM understands context but is slow, can be wrong, and might be down. Together each covers the other's weak spots.
4. **What's a multi-stage build?** One stage builds, another runs. Only the output is copied across, so the final image has no compiler or Maven.
5. **What's an SBOM and why does it matter?** A list of everything in the image. When something like Log4Shell comes out, you can search your SBOMs instead of guessing.
6. **What does cosign keyless signing prove?** That the image was built by this GitHub repo's workflow and hasn't changed since. "Keyless" means it uses a short-lived certificate tied to GitHub's identity, so there's no long-lived key to leak.
7. **Why a startup probe?** Java apps take a while to start. A liveness probe alone could restart the app before it ever finishes booting.
8. **Why only one replica?** SQLite allows one writer and the volume is ReadWriteOnce. For scaling I'd move to PostgreSQL.
9. **How is the JWT secret handled?** Generated at bootstrap, stored as a Kubernetes Secret, mounted as a file, never in Git. Next step: External Secrets or Sealed Secrets.
10. **What would you improve?** Async reviews with a queue, PostgreSQL, a bigger model on a GPU node, admission policies that only allow signed images, and a GitHub Action that uses CodeSentry to review pull requests.
