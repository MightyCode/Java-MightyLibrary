package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.Timer;
import org.joml.Vector3f;

/**
 * The settings of a new sound source: its sound, position, speed, gain, looping...
 */
public final class SoundSourceCreationInfo {
    public String name;
    public Vector3f position;
    public Vector3f speed;
    public float gain;
    public boolean loop;
    public boolean relative;
    public String gainNode;
    public float delay;
    /*
     * Owned source (an ambience, a music): kept until its creator calls ISoundSource.release(), not deleted when it
     * stops, and played again once its sound is reloaded. Otherwise, the manager deletes it as soon as it stops.
     */
    public boolean owned;

    private final Timer timer;

    public SoundSourceCreationInfo(){
        position = new Vector3f();
        speed = new Vector3f();
        gain = 1.0f;
        delay = 0.0f;
        gainNode = "global";

        timer = new Timer();
    }


    void startTimer(){
        timer.start(delay);
    }

    void updateTimer(float seconds){
        timer.update(seconds);
    }

    boolean isTimerFinished(){
        return timer.isFinished();
    }

    public SoundSourceCreationInfo copy(){
        SoundSourceCreationInfo temp = new SoundSourceCreationInfo();

        temp.name = name;
        temp.position = new Vector3f(position);
        temp.speed = new Vector3f(speed);
        temp.gain = gain;
        temp.gainNode = gainNode;
        temp.loop = loop;
        temp.relative = relative;
        temp.delay = delay;
        temp.owned = owned;

        return temp;
    }
}
