package io.github.mightycode.mightylib.network;

import io.github.mightycode.mightylib.utils.Logger;

public final class ClientThread extends CommunicationThread {
    public static final int SLEEP_TIME = 10; // MILLISECONDS

    public static final int TIME_OUT_TIME = 40;

    public static final String HEADER_SEPARATION = "|";

    public ClientTcp client;
    public volatile boolean shouldTryConnection;

    public volatile float timeOutCounter;

    // The real time in seconds: the delay of the network is measured on the thread of the client, outside any engine
    private static float now() {
        return System.nanoTime() / 1_000_000_000.0f;
    }

    public ClientThread() {
        timeOutCounter = now();
    }

    public void shouldTryConnection(){
        shouldTryConnection = true;
    }

    @Override
    public void setup(String configurationName) {
        super.setup(configurationName);
        Logger.Debug(Logger.CATEGORY_NETWORK, "Setting up the client...");
        client = new ClientTcp(this.configuration);
    }


    public ClientTcp getClient() {
        return this.client;
    }

    @Override
    public void reset(){
        super.reset();

        receivedMessageNumber = -1;
        processedMessageNumber = 0;

        shouldTryConnection = false;
        if (client.isConnected())
            client.closeConnection();
    }

    public void run(String configurationName) {
        this.setup(configurationName);
        reset();
        this.running = true;

        try {
            while (this.running){
                // Period of the connection attempts
                //noinspection BusyWait
                Thread.sleep(SLEEP_TIME);

                if (client.isConnected()){
                    if (!messageToSend.isEmpty() && receivedMessageNumber == processedMessageNumber) {
                        String toSend = processedMessageNumber + HEADER_SEPARATION + messageToSend.get(processedMessageNumber);

                        Logger.Debug(Logger.CATEGORY_NETWORK, "Message sent(" + receivedMessageNumber + ") :" + toSend);
                        client.sendMessage(toSend);

                        processedMessageNumber += 1;
                    }

                    String result = client.readMessage();
                    if (result != null) {
                        timeOutCounter = now();

                        if (result.contains("|")) {
                            int numberMessage = Integer.parseInt(result.substring(0, result.indexOf(HEADER_SEPARATION)));
                            if (numberMessage >= receivedMessageNumber)
                                receivedMessageNumber = numberMessage + 1;

                            Logger.Debug(Logger.CATEGORY_NETWORK, "Message received(" + receivedMessageNumber + ") :" + result);

                            result = result.substring(result.indexOf(HEADER_SEPARATION) + 1);

                            if (numberMessage == SPECIAL_ID){
                                receivedMessages.add(new NetworkMessage(SPECIAL_ID, result));
                            } else {
                                receivedMessages.add(new NetworkMessage(receivedMessageNumber - 1, result));
                                messageToSend.remove(receivedMessageNumber - 1);
                            }
                        } else {
                            Logger.Warn(Logger.CATEGORY_ENGINE, "Network message without header, ignored: " + result);
                        }
                    }
                } else if (shouldTryConnection) {
                    client.tryCreateConnection();
                    shouldTryConnection = false;
                }
            }
        } catch (InterruptedException e) {
            // Asked to stop: keep the interrupted state for the thread owner
            Thread.currentThread().interrupt();
        }

        Logger.Debug(Logger.CATEGORY_NETWORK, "End of thread client");
    }

    public boolean hasTimeOut(){
        return now() - timeOutCounter >= TIME_OUT_TIME;
    }

    @Override
    public void doStop() {
        this.running = false;
        if (client != null && client.isConnected()) {
            client.closeConnection();
        }
    }
}
