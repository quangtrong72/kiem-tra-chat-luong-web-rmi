package com.checker.server.config;

import com.checker.server.rmi.ServerRemoteImpl;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import java.rmi.NoSuchObjectException;
import java.rmi.Remote;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

@Configuration
public class RmiServerConfig {

    public static final String RMI_BIND_NAME = "UptimeRmiServer";
    private static final Logger log = LoggerFactory.getLogger(RmiServerConfig.class);

    private final ServerRemoteImpl serverRemote;

    @Value("${rmi.port:1099}")
    private int rmiPort;

    @Value("${rmi.hostname:127.0.0.1}")
    private String rmiHostname;

    // keep a strong reference so the registry is not garbage collected
    private Registry registry;

    public RmiServerConfig(ServerRemoteImpl serverRemote) {
        this.serverRemote = serverRemote;
    }

    @PostConstruct
    public void startRmiRegistry() throws Exception {
        System.setProperty("java.rmi.server.hostname", rmiHostname);
        registry = LocateRegistry.createRegistry(rmiPort);
        registry.rebind(RMI_BIND_NAME, serverRemote);
        log.info("RMI registry started on {}:{}, bound '{}'", rmiHostname, rmiPort, RMI_BIND_NAME);
    }

    @PreDestroy
    public void stopRmiRegistry() {
        try {
            if (registry != null) {
                registry.unbind(RMI_BIND_NAME);
                UnicastRemoteObject.unexportObject(registry, true);
            }
            UnicastRemoteObject.unexportObject((Remote) serverRemote, true);
        } catch (NoSuchObjectException ignored) {
            // already unexported
        } catch (Exception ex) {
            log.warn("Error while stopping RMI registry: {}", ex.getMessage());
        }
    }
}
