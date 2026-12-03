package io.github.mightycode.mightylib.utils;

import io.github.mightycode.mightylib.main.utils.GameTime;

/**
 * Counts the time of the game up to a duration: started, updated at each tick, finished once the duration is reached.
 */
public final class Timer {
    /**
     * Time of activation.
     */
    private float aimedTime;
    private float elapsedTime;

    private boolean stopped;
    private boolean finished;
    private boolean started;

    private boolean elapsedTimeCapped;


    public Timer() {
        aimedTime = 0;
        elapsedTime = 0;

        stopped = false;
        finished = false;
        started = false;

        elapsedTimeCapped = true;
    }


    /** Moves by the duration of the last tick of the engine of the current thread ({@link GameTime#DeltaTime()}). */
    public void update(){
        update(GameTime.DeltaTime());
    }

    /** Moves by this time, in seconds, once started and until stopped or finished. */
    public void update(float seconds){
        if (!stopped && !finished && started){
            elapsedTime += seconds;

            if (elapsedTime >= aimedTime){
                if (elapsedTimeCapped)
                    this.elapsedTime = this.aimedTime;

                finished = true;
            }
        }
    }


    public void start(float aimedTime){
        this.aimedTime = aimedTime;
        resetStart();
    }


    public void resetStart() {
        stopped = false;
        finished = false;
        started = true;
        elapsedTime = 0;
    }


    public void resetStop() {
        resetStart();
        stop();
        started = false;
    }


    public void stop() {
        stopped = true;
    }


    public void restart() {
        stopped = false;
    }


    public boolean isStopped(){
        return stopped;
    }


    public boolean isFinished(){
        return finished;
    }

    public boolean isStarted() { return started; }


    public float getElapsedTime(){
        return elapsedTime;
    }


    public float getAimedTime(){ return aimedTime; }


    public void forceTime(float newElapsedTime){
        if (this.elapsedTimeCapped && elapsedTime > aimedTime){
            elapsedTime = aimedTime;
        } else {
            elapsedTime = newElapsedTime;
        }
    }

    public void forceRandomTime(){
        elapsedTime = (float)Math.random() * this.aimedTime;
    }

    public void setElapsedTimeCapped(boolean value){
        elapsedTimeCapped = value;
    }
}