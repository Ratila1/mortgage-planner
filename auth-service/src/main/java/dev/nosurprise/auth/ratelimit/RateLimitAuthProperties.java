package dev.nosurprise.auth.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Limits of the auth endpoints: protection against password brute force and letter bombing. */
@ConfigurationProperties(prefix = "app.ratelimit.auth")
public class RateLimitAuthProperties {

    private int loginPerMinute = 10;
    private int linkConsumePerMinute = 10;
    private int registerPerMinute = 5;
    private int linkRequestPerMinute = 5;
    private int refreshPerMinute = 30;
    private int logoutPerMinute = 30;
    private Duration window = Duration.ofSeconds(60);

    public int getLoginPerMinute() {
        return loginPerMinute;
    }

    public void setLoginPerMinute(int loginPerMinute) {
        this.loginPerMinute = loginPerMinute;
    }

    public int getLinkConsumePerMinute() {
        return linkConsumePerMinute;
    }

    public void setLinkConsumePerMinute(int linkConsumePerMinute) {
        this.linkConsumePerMinute = linkConsumePerMinute;
    }

    public int getRegisterPerMinute() {
        return registerPerMinute;
    }

    public void setRegisterPerMinute(int registerPerMinute) {
        this.registerPerMinute = registerPerMinute;
    }

    public int getLinkRequestPerMinute() {
        return linkRequestPerMinute;
    }

    public void setLinkRequestPerMinute(int linkRequestPerMinute) {
        this.linkRequestPerMinute = linkRequestPerMinute;
    }

    public int getRefreshPerMinute() {
        return refreshPerMinute;
    }

    public void setRefreshPerMinute(int refreshPerMinute) {
        this.refreshPerMinute = refreshPerMinute;
    }

    public int getLogoutPerMinute() {
        return logoutPerMinute;
    }

    public void setLogoutPerMinute(int logoutPerMinute) {
        this.logoutPerMinute = logoutPerMinute;
    }

    public Duration getWindow() {
        return window;
    }

    public void setWindow(Duration window) {
        this.window = window;
    }
}
