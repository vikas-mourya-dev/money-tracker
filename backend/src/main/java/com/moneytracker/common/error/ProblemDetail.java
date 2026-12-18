package com.moneytracker.common.error;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.springframework.http.HttpStatus;

/**
 * An RFC 9457 problem-details body: type, title, status, detail, instance, plus extra properties at the top level
 * (such as {@code code}). Spring 5 has no such class, so this mirrors Spring 6's.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonPropertyOrder({"type", "title", "status", "detail", "instance"})
public class ProblemDetail {

    private URI type = URI.create("about:blank");
    private String title;
    private final int status;
    private String detail;
    private URI instance;
    private final Map<String, Object> properties = new LinkedHashMap<>();

    private ProblemDetail(int status) {
        this.status = status;
    }

    public static ProblemDetail forStatusAndDetail(HttpStatus status, String detail) {
        ProblemDetail pd = new ProblemDetail(status.value());
        pd.title = status.getReasonPhrase();
        pd.detail = detail;
        return pd;
    }

    public URI getType() {
        return type;
    }

    public void setType(URI type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getStatus() {
        return status;
    }

    public String getDetail() {
        return detail;
    }

    public URI getInstance() {
        return instance;
    }

    public void setInstance(URI instance) {
        this.instance = instance;
    }

    public void setProperty(String name, Object value) {
        properties.put(name, value);
    }

    @JsonAnyGetter
    public Map<String, Object> getProperties() {
        return properties;
    }
}
