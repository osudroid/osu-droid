package ru.nsu.ccfit.zuev.audio.serviceAudio;

import com.un4seen.bass.BASS;
import com.un4seen.bass.BASS_FX;

import java.nio.ByteBuffer;

import ru.nsu.ccfit.zuev.audio.Status;
import ru.nsu.ccfit.zuev.osu.Config;

public class BassAudioFunc {

    public static final int WINDOW_FFT = 1024;

    private int channel = 0;
    private float speed = 1f;
    private float pitchRate = 1f;
    /**
     * The last volume applied to {@link #channel} via {@link #setVolume(float)}, or NaN if none has been applied
     * to the current channel yet.
     */
    private float volume = Float.NaN;
    private boolean adjustPitch;
    private final BASS.BASS_CHANNELINFO channelInfo = new BASS.BASS_CHANNELINFO();

    private ByteBuffer buffer = null;
    private int playFlag = BASS.BASS_STREAM_PRESCAN;
    private boolean isGaming = false;

    /**
     * The channel's frequency, in Hz.
     */
    private float frequency;

    public BassAudioFunc() {
    }

    public synchronized boolean pause() {
        return BASS.BASS_ChannelPause(channel);
    }

    public synchronized boolean resume() {
        setEndSync();

        if (BASS.BASS_ChannelPlay(channel, false))
        {
            setVolume(Config.getBgmVolume());
            return true;
        }
        return false;
    }

    public synchronized boolean preLoad(String filePath, float speed, boolean adjustPitch, boolean isLoop) {
        setLoop(isLoop);
        return preLoad(filePath, speed, adjustPitch);
    }

    public synchronized boolean preLoad(String filePath, float speed, boolean adjustPitch) {
        doClear();

        channel = BASS.BASS_StreamCreateFile(filePath, 0, 0, playFlag | BASS.BASS_STREAM_DECODE);
        channel = BASS_FX.BASS_FX_TempoCreate(channel, BASS.BASS_STREAM_AUTOFREE);
        volume = Float.NaN;

        if (channel == 0) {
            this.speed = 1;
            this.adjustPitch = false;

            return false;
        }

        BASS.BASS_ChannelGetInfo(channel, channelInfo);
        frequency = channelInfo.freq;

        this.pitchRate = 1f;
        setSpeed(speed);
        setAdjustPitch(adjustPitch);

        BASS.BASS_ChannelSetAttribute(channel, BASS.BASS_ATTRIB_BUFFER, 0.1f);

        return true;
    }

    public synchronized boolean play() {
        return play(true);
    }

    /**
     * Plays the channel, resuming it if it is paused.
     *
     * @param restart Whether to play from the beginning if the channel is not paused. If {@code false},
     * the channel plays from its current position, such as one set by {@link #jump(int)}.
     * @return Whether the channel is playing.
     */
    public synchronized boolean play(boolean restart) {
        if (channel != 0 && BASS.BASS_ChannelIsActive(channel) == BASS.BASS_ACTIVE_PAUSED) {
            return resume();
        } else if (channel != 0) {
            setEndSync();
            if (BASS.BASS_ChannelPlay(channel, restart))
            {
                setVolume(Config.getBgmVolume());
                return true;
            }
        }
        return false;
    }

    public synchronized boolean stop() {
        if (channel != 0) {
            BASS.BASS_ChannelStop(channel);
            return BASS.BASS_StreamFree(channel);
        }
        return false;
    }

    public synchronized boolean jump(int ms) {
        if (channel != 0 && ms > 0) {
            long skipPosition = BASS.BASS_ChannelSeconds2Bytes(channel, ms / 1000.0);

            return BASS.BASS_ChannelSetPosition(channel, skipPosition,
                    speed == 1f ? BASS.BASS_POS_BYTE : BASS.BASS_POS_DECODE);
        }

        return false;
    }

    public synchronized Status getStatus() {
        if (channel == 0) return Status.STOPPED;

        return switch (BASS.BASS_ChannelIsActive(channel)) {
            case BASS.BASS_ACTIVE_STOPPED -> Status.STOPPED;
            case BASS.BASS_ACTIVE_PAUSED -> Status.PAUSED;
            case BASS.BASS_ACTIVE_PLAYING -> Status.PLAYING;
            default -> Status.STALLED;
        };
    }

    public synchronized double getPosition() {
        if (channel != 0) {
            long pos = BASS.BASS_ChannelGetPosition(channel, BASS.BASS_POS_BYTE);
            if (pos != -1) {
                return BASS.BASS_ChannelBytes2Seconds(channel, pos) * 1000;
            }
        }
        return 0;
    }

    public synchronized int getLength() {
        if (channel != 0) {
            long length = BASS.BASS_ChannelGetLength(channel, BASS.BASS_POS_BYTE);
            if (length != -1) {
                return (int) (BASS.BASS_ChannelBytes2Seconds(channel, length) * 1000);
            }
        }
        return 0;
    }

    public synchronized float[] getSpectrum() {
        if (BASS.BASS_ChannelIsActive(channel) != BASS.BASS_ACTIVE_PLAYING) {
            return null;
        }
        if (buffer == null) {
            buffer = ByteBuffer.allocateDirect(WINDOW_FFT << 1);
            buffer.order(null);
        }
        BASS.BASS_ChannelGetData(channel, buffer, BASS.BASS_DATA_FFT1024);
        int resSize = WINDOW_FFT >> 1;
        float[] spectrum = new float[resSize];
        buffer.asFloatBuffer().get(spectrum);
        return spectrum;
    }

    private void doClear() {
        if (channel != 0 && BASS.BASS_ChannelIsActive(channel) == BASS.BASS_ACTIVE_PLAYING) {
            BASS.BASS_ChannelStop(channel);
        }
        BASS.BASS_StreamFree(channel);
    }

    public synchronized void setLoop(boolean isLoop) {
        if (isLoop) {
            playFlag |= BASS.BASS_SAMPLE_LOOP;
        } else {
            playFlag ^= BASS.BASS_SAMPLE_LOOP;
        }
    }

    public float getSpeed() {
        return speed;
    }

    public synchronized void setSpeed(float speed) {
        this.speed = speed;
        onAudioEffectChange();
    }

    public synchronized void setAdjustPitch(boolean adjustPitch) {
        this.adjustPitch = adjustPitch;
        onAudioEffectChange();
    }

    public synchronized void setPitchRate(float pitchRate) {
        this.pitchRate = pitchRate;
        onAudioEffectChange();
    }

    public synchronized void setFrequencyForcefully(float frequency) {
        if (channel == 0) {
            return;
        }
        this.frequency = frequency;
        BASS.BASS_ChannelSetAttribute(channel, BASS_FX.BASS_ATTRIB_TEMPO_FREQ, frequency);
        BASS.BASS_ChannelSetAttribute(channel, BASS_FX.BASS_ATTRIB_TEMPO, 0);
    }

    public float getFrequency() {
        return frequency;
    }

    public synchronized float getVolume() {
        BASS.FloatValue volume = new BASS.FloatValue();
        if (channel != 0) {
            BASS.BASS_ChannelGetAttribute(channel, BASS.BASS_ATTRIB_VOL, volume);
        }
        return volume.value;
    }

    public synchronized void setVolume(float volume) {
        // Some callers set the volume every frame, so skip the native call when it is unchanged.
        if (channel != 0 && volume != this.volume) {
            this.volume = volume;
            BASS.BASS_ChannelSetAttribute(channel, BASS.BASS_ATTRIB_VOL, volume);
        }
    }

    public synchronized void setGaming(boolean isGaming) {
        System.out.println("Audio Service Running In Game: " + isGaming);
        this.isGaming = isGaming;
    }

    public synchronized void freeALL() {
        BASS.BASS_Free();
    }

    private void setEndSync() {
        BASS.BASS_ChannelSetSync(channel, BASS.BASS_SYNC_END, 0, (handle, channel, data, user) -> {
            if (isGaming) {
                stop();
            }
        }, 0);
    }

    private void onAudioEffectChange() {
        if (channel == 0) {
            return;
        }

        frequency = channelInfo.freq * pitchRate;

        // If adjust pitch is used, speed also scales the pitch's frequency.
        if (adjustPitch) {
            frequency *= speed;
        }

        BASS.BASS_ChannelSetAttribute(channel, BASS_FX.BASS_ATTRIB_TEMPO_FREQ, frequency);

        // No need to adjust TEMPO in adjustPitch mode since speed is already accounted for in TEMPO_FREQ.
        BASS.BASS_ChannelSetAttribute(channel, BASS_FX.BASS_ATTRIB_TEMPO, adjustPitch ? 0 : (speed - 1) * 100);
    }
}
