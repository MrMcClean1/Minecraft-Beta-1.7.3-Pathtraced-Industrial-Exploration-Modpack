package com.mrmcclean.eebalance.music;

import com.mrmcclean.eebalance.mixin.SoundEntryAccessor;
import com.mrmcclean.eebalance.mixin.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundManager;
import paulscode.sound.SoundSystem;

import java.util.*;

/**
 * The music player (MusicScreen, the J key): every song in the game's music list (Beta's, the Aether's, the pack's),
 * play a chosen one, pause and resume, skip to another, stop. With "Back to back" on, the next song starts when one
 * ends; off, the game waits its usual 10 to 20 minutes between songs.
 */
public final class MusicPlayer {
    private MusicPlayer() {}

    private static final String CHANNEL = "BgMusic";
    public static boolean paused, backToBack;
    /** What's playing (or paused): its name in the music list, or null. */
    public static String nowPlaying;
    private static final Random random = new Random();

    static Minecraft mc() { return (Minecraft) net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance(); }

    private static SoundSystem system() { try { return SoundManagerAccessor.eebalance$soundSystem(); } catch (Throwable t) { return null; } }

    /** Every song, sorted by name (duplicates of a name: the first). */
    @SuppressWarnings("unchecked")
    public static List<Sound> songs() {
        Minecraft mc = mc();
        List<Sound> out = new ArrayList<>();
        if (mc == null || mc.soundManager == null) return out;
        try {
            Object music = ((SoundManagerAccessor) mc.soundManager).eebalance$music();
            Set<String> seen = new HashSet<>();
            for (Object o : ((SoundEntryAccessor) music).eebalance$loadedSounds()) if (o instanceof Sound s && seen.add(s.id)) out.add(s);
        } catch (Throwable ignored) {}
        out.sort(Comparator.comparing(MusicPlayer::title));
        return out;
    }

    /** "piano1", "Aether: aether1", "Pack: november snow" from the game's sound names. */
    public static String title(Sound s) { return title(s.id); }

    public static String title(String id) {
        if (id == null) return "";
        String n = id.replace('\\', '/');
        String ns = null;
        int colon = n.indexOf(':');
        if (colon > 0) { ns = n.substring(0, colon); n = n.substring(colon + 1); }
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("\\.(ogg|mp3|mus)$", "").replace('_', ' ');
        if (ns == null || ns.equals("minecraft")) return n;
        return (ns.equals("eebalance") ? "Pack" : Character.toUpperCase(ns.charAt(0)) + ns.substring(1)) + ": " + n;
    }

    public static boolean playing() { SoundSystem s = system(); return s != null && s.playing(CHANNEL); }

    public static void play(Sound s) {
        SoundSystem sys = system();
        Minecraft mc = mc();
        if (sys == null || s == null || mc == null || mc.options.musicVolume <= 0) return;
        try { if (sys.playing(CHANNEL)) sys.stop(CHANNEL); } catch (Throwable ignored) {}
        sys.backgroundMusic(CHANNEL, s.soundFile, s.id, false);
        sys.setVolume(CHANNEL, mc.options.musicVolume);
        sys.play(CHANNEL);
        nowPlaying = s.id;
        paused = false;
    }

    public static void pauseOrResume() {
        SoundSystem sys = system();
        if (sys == null || nowPlaying == null) return;
        if (paused) { sys.play(CHANNEL); paused = false; }
        else if (sys.playing(CHANNEL)) { sys.pause(CHANNEL); paused = true; }
    }

    public static void stop() {
        SoundSystem sys = system();
        if (sys != null) try { sys.stop(CHANNEL); } catch (Throwable ignored) {}
        nowPlaying = null;
        paused = false;
        Minecraft mc = mc();
        if (mc != null && mc.soundManager != null) ((SoundManagerAccessor) mc.soundManager).eebalance$setTimeUntilNextSong(12000 + random.nextInt(12000));
    }

    /** Another song than this one, at random. */
    public static void skip() {
        List<Sound> all = songs();
        if (all.isEmpty()) return;
        List<Sound> others = new ArrayList<>();
        for (Sound s : all) if (!s.id.equals(nowPlaying)) others.add(s);
        play((others.isEmpty() ? all : others).get(random.nextInt(others.isEmpty() ? all.size() : others.size())));
    }

    /**
     * Called at the start of the game's music tick. True: the game's tick shouldn't run (paused, so it doesn't start
     * a new song; or back to back has just started the next one).
     */
    public static boolean tick(SoundManager sm) {
        if (paused) return true;
        if (nowPlaying != null && !playing()) nowPlaying = null; // it ended
        if (backToBack && nowPlaying == null) {
            Minecraft mc = mc();
            if (mc != null && mc.options.musicVolume > 0 && !(system() != null && system().playing("streaming"))) { skip(); return true; }
        }
        return false;
    }
}
