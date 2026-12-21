package com.aireview.platform.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "llm")
public class LlmProperties {

    private String provider = "ollama";
    private String baseUrl = "http://localhost:11434";
    private String model = "qwen2.5:1.5b";
    private int timeoutSeconds = 120;
    private int maxCodeChars = 12000;
    private double temperature = 0.2;
    private int numCtx = 8192;

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public int getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    public int getMaxCodeChars() { return maxCodeChars; }
    public void setMaxCodeChars(int maxCodeChars) { this.maxCodeChars = maxCodeChars; }
    public double getTemperature() { return temperature; }
    public void setTemperature(double temperature) { this.temperature = temperature; }
    public int getNumCtx() { return numCtx; }
    public void setNumCtx(int numCtx) { this.numCtx = numCtx; }
}
