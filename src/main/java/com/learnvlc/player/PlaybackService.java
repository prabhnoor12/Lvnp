package com.learnvlc.player;

import javafx.embed.swing.SwingNode;
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent;

import java.io.File;

/** VLC/libVLC adapter. JavaFX code uses this service instead of calling vlcj directly. */
public final class PlaybackService implements AutoCloseable {
    private final EmbeddedMediaPlayerComponent component;

    public PlaybackService() { component = new EmbeddedMediaPlayerComponent(); }

    public SwingNode createVideoNode() {
        SwingNode node = new SwingNode();
        node.setContent(component);
        return node;
    }

    public void open(File file) { component.mediaPlayer().media().play(file.getAbsolutePath()); }
    public void play() { component.mediaPlayer().controls().play(); }
    public void pause() { component.mediaPlayer().controls().pause(); }
    public void stop() { component.mediaPlayer().controls().stop(); }
    public void seekTo(long milliseconds) { component.mediaPlayer().controls().setTime(milliseconds); }
    public void setRate(double rate) { component.mediaPlayer().controls().setRate((float) rate); }
    public long currentTimeMs() { return component.mediaPlayer().status().time(); }
    public long durationMs() { return component.mediaPlayer().status().length(); }
    public boolean isPlaying() { return component.mediaPlayer().status().isPlaying(); }
    public EmbeddedMediaPlayerComponent component() { return component; }

    @Override public void close() { component.release(); }
}
