package com.kyfstore.ClientChatPlus.chat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

public class WaterMediaBridge {
    private static Boolean available = null;
    private static Class<?> playerApiClass;
    private static Class<?> mediaPlayerClass;
    private static Class<?> mrlClass;
    private static Thread renderThread;
    private static Executor renderExecutor;

    public static boolean isAvailable() {
        if (available != null) return available;
        try {
            playerApiClass = Class.forName("org.watermedia.api.player.PlayerAPI");
            mediaPlayerClass = Class.forName("org.watermedia.api.player.MediaPlayer");
            mrlClass = Class.forName("org.watermedia.api.player.MRL");
            available = true;
            return true;
        } catch (Throwable t) {
            available = false;
            return false;
        }
    }

    public static VideoPlayerHandle createPlayer(String url) {
        if (!isAvailable()) return null;
        try {
            if (renderThread == null) {
                renderThread = Thread.currentThread();
                renderExecutor = cmd -> Minecraft.getInstance().execute(cmd);
            }
            Method mrlMethod = playerApiClass.getMethod("mrl", String.class);
            Object mrl = mrlMethod.invoke(null, url);
            return new VideoHandle(url, mrl);
        } catch (Throwable t) {
            return null;
        }
    }

    public static class VideoHandle implements VideoPlayerHandle {
        private final String url;
        private final Object mrl;
        private final Identifier textureId;
        private Object player;
        private boolean initFailed = false;

        private GpuTexture gpuTexture;
        private GpuTextureView textureView;
        private TextureResources textureResources;
        private int texWidth = -1;
        private int texHeight = -1;

        private boolean muted = false;
        private boolean paused = true;
        private int volume = 100;

        public VideoHandle(String url, Object mrl) {
            this.url = url;
            this.mrl = mrl;
            this.textureId = Identifier.fromNamespaceAndPath("clientchatplus", "video/" + UUID.randomUUID().toString().replace("-", ""));
        }

        private void tryBuildPlayer() {
            if (player != null || initFailed) return;
            try {
                Object status = mrlClass.getMethod("status").invoke(mrl);
                String statusName = status != null ? status.toString() : "UNKNOWN";
                if ("FETCHING".equals(statusName) || "WAITING".equals(statusName)) {
                    return;
                }
                if ("ERROR".equals(statusName)) {
                    initFailed = true;
                    return;
                }

                Method alEngineMethod = playerApiClass.getMethod("alEngine");
                Supplier<Object> gfxSupplier = () -> {
                    try {
                        // Prefer CPU/memory engine so Vulkan & OpenGL both work without a GL context
                        for (String methodName : new String[]{"memoryEngine", "memEngine", "rawEngine"}) {
                            try {
                                Method m = playerApiClass.getMethod(methodName, Thread.class, Executor.class);
                                return m.invoke(null, renderThread, renderExecutor);
                            } catch (NoSuchMethodException ignored) {
                            }
                            try {
                                Method m = playerApiClass.getMethod(methodName);
                                return m.invoke(null);
                            } catch (NoSuchMethodException ignored) {
                            }
                        }
                        return null;
                    } catch (Throwable t) {
                        return null;
                    }
                };
                Supplier<Object> sfxSupplier = () -> {
                    try {
                        return alEngineMethod.invoke(null);
                    } catch (Throwable t) {
                        return null;
                    }
                };

                Method playerMethod = playerApiClass.getMethod("player", mrlClass, Supplier.class, Supplier.class);
                Object created = playerMethod.invoke(null, mrl, gfxSupplier, sfxSupplier);
                if (created != null) {
                    this.player = created;
                    this.paused = true;
                    try {
                        mediaPlayerClass.getMethod("startPaused").invoke(this.player);
                    } catch (Throwable ignored) {
                        mediaPlayerClass.getMethod("start").invoke(this.player);
                        mediaPlayerClass.getMethod("pause", boolean.class).invoke(this.player, true);
                    }
                    ChatHistoryManager.getInstance().invalidateLayouts();
                } else {
                    Object afterStatus = mrlClass.getMethod("status").invoke(mrl);
                    if (afterStatus != null && !"FETCHING".equals(afterStatus.toString())) {
                        initFailed = true;
                    }
                }
            } catch (Throwable t) {
                initFailed = true;
            }
        }

        private ByteBuffer extractFrameBuffer() {
            for (String methodName : new String[]{"buffer", "frameBuffer", "rawBuffer", "data", "pixels"}) {
                try {
                    Object res = mediaPlayerClass.getMethod(methodName).invoke(player);
                    if (res instanceof ByteBuffer buf) {
                        return buf;
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        }

        private void ensureTextureAllocated(int w, int h) {
            if (gpuTexture != null && texWidth == w && texHeight == h) {
                return;
            }
            TextureResources oldResources = this.textureResources;

            GpuDevice device = RenderSystem.getDevice();
            this.gpuTexture = device.createTexture(
                    () -> "clientchatplus_watermedia_" + textureId.getPath(),
                    GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
                    GpuFormat.RGBA8_UNORM,
                    w, h, 1, 1
            );
            this.textureView = device.createTextureView(this.gpuTexture);
            this.textureResources = new TextureResources(
                    this.gpuTexture,
                    this.textureView,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
            );
            this.texWidth = w;
            this.texHeight = h;

            Minecraft.getInstance().getTextureManager().registerProvider(
                    this.textureId,
                    new ExternalTextureProvider(this.textureResources)
            );

            if (oldResources != null) {
                oldResources.close();
            }
            ChatHistoryManager.getInstance().invalidateLayouts();
        }

        @Override
        public Identifier updateAndGetTextureId() {
            if (player == null) {
                tryBuildPlayer();
                if (player == null) return null;
            }
            try {
                int w = getWidth();
                int h = getHeight();
                if (w <= 0 || h <= 0) return null;

                ByteBuffer frameBuffer = extractFrameBuffer();
                if (frameBuffer == null) return null;

                ensureTextureAllocated(w, h);

                ByteBuffer slice = frameBuffer.duplicate();
                slice.rewind();
                int expectedBytes = w * h * 4;
                if (slice.remaining() >= expectedBytes) {
                    slice.limit(expectedBytes);
                    RenderSystem.getDevice()
                            .createCommandEncoder()
                            .writeToTexture(this.gpuTexture, slice, 0, 0, 0, 0, w, h);
                }

                return textureId;
            } catch (Throwable t) {
                return null;
            }
        }

        @Override
        public int getWidth() {
            if (player == null) return 0;
            try {
                Object res = mediaPlayerClass.getMethod("width").invoke(player);
                return (res instanceof Number num) ? num.intValue() : 0;
            } catch (Throwable t) {
                return 0;
            }
        }

        @Override
        public int getHeight() {
            if (player == null) return 0;
            try {
                Object res = mediaPlayerClass.getMethod("height").invoke(player);
                return (res instanceof Number num) ? num.intValue() : 0;
            } catch (Throwable t) {
                return 0;
            }
        }

        @Override
        public boolean isBroken() {
            if (initFailed) return true;
            if (player == null) return false;
            try {
                Object status = mediaPlayerClass.getMethod("status").invoke(player);
                return status != null && "ERROR".equals(status.toString());
            } catch (Throwable t) {
                return false;
            }
        }
        @Override
        public boolean isPaused() {
            return paused;
        }
        @Override
        public boolean isMuted() {
            return muted;
        }
        @Override
        public void togglePause() {
            if (player == null) return;
            paused = !paused;
            try {
                mediaPlayerClass.getMethod("pause", boolean.class).invoke(player, paused);
            } catch (Throwable t) {
            }
        }
        @Override
        public void toggleMute() {
            if (player == null) return;
            muted = !muted;
            try {
                mediaPlayerClass.getMethod("mute", boolean.class).invoke(player, muted);
            } catch (Throwable t) {
            }
        }
        @Override
        public int getVolume() {
            return muted ? 0 : volume;
        }
        @Override
        public void setVolume(int vol) {
            this.volume = Math.clamp(vol, 0, 100);
            this.muted = (this.volume == 0);
            if (player == null) return;
            try {
                mediaPlayerClass.getMethod("mute", boolean.class).invoke(player, this.muted);
                mediaPlayerClass.getMethod("volume", int.class).invoke(player, this.volume);
            } catch (Throwable ignored) {
            }
        }
        @Override
        public long getTimeMs() {
            if (player == null) return 0L;
            try {
                Object res = mediaPlayerClass.getMethod("time").invoke(player);
                return (res instanceof Number num) ? Math.max(0L, num.longValue()) : 0L;
            } catch (Throwable ignored) {
                return 0L;
            }
        }
        @Override
        public long getDurationMs() {
            if (player == null) return 0L;
            try {
                Object res = mediaPlayerClass.getMethod("duration").invoke(player);
                return (res instanceof Number num) ? Math.max(0L, num.longValue()) : 0L;
            } catch (Throwable ignored) {
                return 0L;
            }
        }
        @Override
        public void seekMs(long targetMs) {
            if (player == null) return;
            try {
                mediaPlayerClass.getMethod("seek", long.class).invoke(player, Math.max(0L, targetMs));
            } catch (Throwable ignored) {
            }
        }
        @Override
        public void release() {
            if (player != null) {
                try {
                    mediaPlayerClass.getMethod("release").invoke(player);
                } catch (Throwable ignored) {
                }
                player = null;
            }
            Minecraft.getInstance().execute(() -> {
                Minecraft.getInstance().getTextureManager().release(textureId);
                if (textureResources != null) {
                    textureResources.close();
                    textureResources = null;
                }
                gpuTexture = null;
                textureView = null;
            });
        }
    }
}