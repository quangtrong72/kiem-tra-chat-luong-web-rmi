package com.checker.shared.dto;

import java.io.Serializable;

public class LoginResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private boolean success;
    private int workerId;
    private String nodeName;
    private String message;

    public LoginResponse() {
    }

    public LoginResponse(boolean success, int workerId, String nodeName, String message) {
        this.success = success;
        this.workerId = workerId;
        this.nodeName = nodeName;
        this.message = message;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public int getWorkerId() {
        return workerId;
    }

    public void setWorkerId(int workerId) {
        this.workerId = workerId;
    }

    public String getNodeName() {
        return nodeName;
    }

    public void setNodeName(String nodeName) {
        this.nodeName = nodeName;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    @Override
    public String toString() {
        return "LoginResponse{"
                + "success=" + success
                + ", workerId=" + workerId
                + ", nodeName='" + nodeName + '\''
                + ", message='" + message + '\''
                + '}';
    }
}
