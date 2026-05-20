package com.example.contentsafety.domain.model.reflection;

public class ReflectionRuntimeConfig {
    private boolean enabled = true;
    private String provider = "deepseek";
    private String apiBase = "https://api.deepseek.com";
    private String apiKey = "";
    private String model = "deepseek-chat";
    private int maxCasesPerRun = 12;
    private int requestTimeoutSeconds = 120;
    private double temperature = 0.0;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getApiBase() { return apiBase; }
    public void setApiBase(String apiBase) { this.apiBase = apiBase; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public int getMaxCasesPerRun() { return maxCasesPerRun; }
    public void setMaxCasesPerRun(int maxCasesPerRun) { this.maxCasesPerRun = maxCasesPerRun; }
    public int getRequestTimeoutSeconds() { return requestTimeoutSeconds; }
    public void setRequestTimeoutSeconds(int requestTimeoutSeconds) { this.requestTimeoutSeconds = requestTimeoutSeconds; }
    public double getTemperature() { return temperature; }
    public void setTemperature(double temperature) { this.temperature = temperature; }
}
