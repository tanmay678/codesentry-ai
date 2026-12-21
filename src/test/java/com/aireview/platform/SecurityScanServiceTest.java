package com.aireview.platform;

import com.aireview.platform.dto.LlmAnalysisResult;
import com.aireview.platform.service.SecurityScanService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit tests for the static rule engine: no Spring context, no LLM. */
class SecurityScanServiceTest {

    private final SecurityScanService scanner = new SecurityScanService();

    private List<String> categories(String code) {
        return scanner.scan(code).stream().map(LlmAnalysisResult.Finding::category).toList();
    }

    @Test
    void detectsSqlInjectionFromStringConcatenation() {
        String code = "String q = \"SELECT * FROM users WHERE id = \" + userId;";
        assertThat(categories(code)).contains("SQL Injection");
    }

    @Test
    void detectsHardcodedSecret() {
        assertThat(categories("String password = \"hunter2hunter2\";")).contains("Hardcoded Secret");
    }

    @Test
    void detectsCommandInjection() {
        assertThat(categories("Runtime.getRuntime().exec(\"ping \" + host);")).contains("Command Injection");
    }

    @Test
    void detectsWeakCryptography() {
        assertThat(categories("MessageDigest md = MessageDigest.getInstance(\"MD5\");")).contains("Weak Cryptography");
    }

    @Test
    void detectsXss() {
        assertThat(categories("element.innerHTML = userInput;")).contains("XSS");
    }

    @Test
    void reportsTheCorrectLineNumber() {
        String code = "int a = 1;\nint b = 2;\nString token = \"abcd1234secret\";";
        List<LlmAnalysisResult.Finding> findings = scanner.scan(code);
        assertThat(findings).anySatisfy(f -> {
            assertThat(f.category()).isEqualTo("Hardcoded Secret");
            assertThat(f.lineNumber()).isEqualTo(3);
        });
    }

    @Test
    void cleanCodeHasNoFindings() {
        String code = """
                public int add(int a, int b) {
                    return a + b;
                }
                """;
        assertThat(scanner.scan(code)).isEmpty();
    }

    @Test
    void localhostHttpIsNotFlagged() {
        assertThat(categories("String url = \"http://localhost:8080/api\";")).doesNotContain("Insecure HTTP");
    }
}
