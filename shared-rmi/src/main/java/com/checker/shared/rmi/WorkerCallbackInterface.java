package com.checker.shared.rmi;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface WorkerCallbackInterface extends Remote {

    void assignUrlBatch(int jobId, List<String> urls) throws RemoteException;

    void assignFailoverBatch(int jobId, List<String> urls, String fromWorkerName, String reason) throws RemoteException;

    void cancelJob(int jobId) throws RemoteException;

    void disconnectByAdmin(String reason) throws RemoteException;

    boolean ping() throws RemoteException;
}
