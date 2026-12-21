package com.aireview.platform.service;

import com.aireview.platform.dto.LlmAnalysisResult;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fast, deterministic, explainable static analysis pass. Runs before/alongside
 * the LLM call so the platform still produces useful signal even if the
 * privately deployed model is offline or slow. Findings are expressed with the
 * same shape as LLM findings so both sources can be merged uniformly.
 */
@Service
public class SecurityScanService {

    private record Rule(String category, String severity, String title, Pattern pattern, String recommendation) {}

    private final List<Rule> rules = List.of(
            new Rule("SQL Injection", "CRITICAL", "Possible SQL Injection via string concatenation",
                    Pattern.compile("(?i)(SELECT|INSERT|UPDATE|DELETE)\\s.{0,80}\\+\\s*\\w+|createStatement\\(\\).{0,40}execute"),
                    "Use parameterized queries / PreparedStatement or an ORM instead of concatenating user input into SQL."),

            new Rule("Hardcoded Secret", "CRITICAL", "Hardcoded credential or API key",
                    Pattern.compile("(?i)(password|secret|api[_-]?key|token)\\s*=\\s*\"[^\"]{4,}\""),
                    "Move secrets to environment variables or a secrets manager (Vault, AWS Secrets Manager, etc.)."),

            new Rule("Command Injection", "CRITICAL", "Possible OS command injection",
                    Pattern.compile("(?i)Runtime\\.getRuntime\\(\\)\\.exec\\(|ProcessBuilder\\(.*\\+"),
                    "Avoid building shell commands from user input; use safe APIs and allow-list arguments."),

            new Rule("Insecure Deserialization", "HIGH", "Unsafe deserialization of untrusted data",
                    Pattern.compile("(?i)ObjectInputStream|readObject\\(|pickle\\.loads|yaml\\.load\\("),
                    "Avoid deserializing untrusted data; use safe formats (JSON with a strict schema) or allow-lists."),

            new Rule("Weak Cryptography", "HIGH", "Use of a weak/broken hashing or cipher algorithm",
                    Pattern.compile("(?i)\\b(MD5|SHA1|DES|RC4)\\b"),
                    "Use modern algorithms: SHA-256/512, bcrypt/argon2 for passwords, AES-GCM for symmetric encryption."),

            new Rule("XSS", "HIGH", "Potential Cross-Site Scripting via unescaped output",
                    Pattern.compile("(?i)innerHTML\\s*=|document\\.write\\(|dangerouslySetInnerHTML"),
                    "Escape/encode output or use framework-safe rendering (textContent, React's default escaping)."),

            new Rule("Path Traversal", "HIGH", "Possible path traversal from unvalidated file path input",
                    Pattern.compile("(?i)new File\\(.*\\+|Paths\\.get\\(.*\\+"),
                    "Validate and canonicalize file paths; reject paths containing '..' and restrict to an allow-listed directory."),

            new Rule("Insecure HTTP", "MEDIUM", "Plaintext HTTP endpoint referenced",
                    Pattern.compile("http://(?!localhost|127\\.0\\.0\\.1)"),
                    "Use HTTPS/TLS for all network communication, especially when credentials or PII are transmitted."),

            new Rule("Debug/Logging Leak", "LOW", "Sensitive data potentially logged or printed",
                    Pattern.compile("(?i)(System\\.out\\.print|console\\.log|print\\()\\(.{0,60}(password|token|secret)"),
                    "Never log secrets or credentials; mask or omit sensitive fields from logs."),

            new Rule("Generic Exception Handling", "LOW", "Overly broad exception handling",
                    Pattern.compile("catch\\s*\\(\\s*(Exception|Throwable)\\s+\\w+\\s*\\)\\s*\\{\\s*}"),
                    "Avoid empty/broad catch blocks; handle specific exceptions and log or rethrow appropriately.")
    );

    public List<LlmAnalysisResult.Finding> scan(String sourceCode) {
        List<LlmAnalysisResult.Finding> findings = new ArrayList<>();
        String[] lines = sourceCode.split("\\r?\\n");

        for (Rule rule : rules) {
            for (int i = 0; i < lines.length; i++) {
                Matcher m = rule.pattern().matcher(lines[i]);
                if (m.find()) {
                    findings.add(new LlmAnalysisResult.Finding(
                            rule.severity(),
                            rule.category(),
                            rule.title(),
                            "Static rule matched on line " + (i + 1) + ": `" + lines[i].trim() + "`",
                            i + 1,
                            rule.recommendation()
                    ));
                }
            }
        }
        return findings;
    }
}
