package io.github.mightycode.mightylib.network;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.Resources;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;

public abstract class CommunicationThread extends Thread {
    public static final int SPECIAL_ID = -1;
    // Messages are sent from the engine while the thread runs
    private final AtomicInteger messageIdCounter = new AtomicInteger();
    protected int processedMessageNumber;
    protected int receivedMessageNumber;

    protected volatile boolean running;
    protected final ArrayList<NetworkMessage> receivedMessages;

    protected final HashMap<Integer, String> messageToSend;

    protected NetworkConfiguration configuration;


    // The thread runs apart from the engine: the resources are taken from the engine of the thread that creates it,
    // view or not (a worker task of the engine has its engine, not a view)
    private final Resources resources = Engine.current().resources();

    CommunicationThread(){
        // Named for profilers and thread dumps, daemon so it never keeps the program alive
        super("MightyLibrary-Network");
        setDaemon(true);

        receivedMessages = new ArrayList<>();
        messageToSend = new HashMap<>();
    }

    public void setup(String configurationName){
        configuration = resources.getResource(NetworkConfiguration.class,
                configurationName);

        messageIdCounter.set(0);
        processedMessageNumber = 0;
        receivedMessageNumber = 0;
    }

    public void reset(){
        messageIdCounter.set(0);
        processedMessageNumber = 0;
        receivedMessageNumber = 0;

        receivedMessages.clear();
        messageToSend.clear();
    }

    @Override
    public void run() {}
    public boolean isRunning(){ return running; }

    public boolean didReceiveMessage() {
        return !receivedMessages.isEmpty();
    }

    public final NetworkMessage[] message() {
        NetworkMessage[] result = new NetworkMessage[receivedMessages.size()];
        receivedMessages.toArray(result);
        receivedMessages.clear();

        return result;

    }

    public final int sendMessage(String message) {
        int id = messageIdCounter.getAndIncrement();
        messageToSend.put(id, message);
        return id;
    }

    public abstract void doStop();
}
