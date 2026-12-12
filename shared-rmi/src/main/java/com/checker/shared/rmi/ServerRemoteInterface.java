package com.checker.shared.rmi;

import com.checker.shared.dto.LoginResponse;
import com.checker.shared.dto.UrlCheckResultDTO;
import com.checker.shared.dto.WorkerTelemetryDTO;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface ServerRemoteInterface extends Remote {

    LoginResponse loginAndRegister(String username, String password, WorkerCallbackInterface callback)
            throws RemoteException;

    void submitTaskResult(int jobId, int workerId, List<UrlCheckResultDTO> results)
            throws RemoteException;

    void submitSingleResult(int jobId, int workerId, UrlCheckResultDTO result)
            throws RemoteException;

    void heartbeat(int workerId) throws RemoteException;

    void heartbeat(int workerId, WorkerTelemetryDTO telemetry) throws RemoteException;

    void logout(int workerId) throws RemoteException;
}
