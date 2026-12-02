package io.github.mightycode.mightylib.network;

import io.github.mightycode.mightylib.utils.Logger;

public abstract class ServerThread extends CommunicationThread{
    private ServerTcp server;
    private final boolean listening;

    // Package-private: the hierarchy is closed, its subclasses are in this package
    ServerThread() {
        this.running = true;listening = true;
    }

    @Override
    public void setup(String configurationName){
        super.setup(configurationName);
        Logger.Debug(Logger.CATEGORY_NETWORK, "Setting up the server...");
        server = new ServerTcp(this.configuration);
        server.tryCreateConnection();
    }
    public boolean isListening() {
        return listening;
    }
    public void run(String configurationName) {
        this.setup(configurationName);
        //Todo
    }

    @Override
    public void doStop() {
        this.running = false;
        // The port too, with or without a client
        if (server != null)
            server.closeConnection();
    }
}
