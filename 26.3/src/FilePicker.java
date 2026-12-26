package dev.pocket;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

/**
 * The system "open file" window. 26.3 dropped tinyfd, and SDL's dialog answers later on
 * another thread, so results always come back on the game thread.
 */
final class FilePicker {
    private static final AtomicBoolean showing = new AtomicBoolean();

    private FilePicker() {}

    static void open(String title, boolean pictures, Consumer<Path> selected, Runnable failed) {
        show(title, pictures, path -> {if (path != null) selected.accept(path);}, failed);
    }

    /** For worker threads only: the game thread has to keep running for the dialog to answer. */
    static String await(String title, boolean pictures) throws java.io.IOException {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) throw new IllegalStateException("File dialog would block the game");
        var answer = new CompletableFuture<Path>();
        mc.execute(() -> show(title, pictures, answer::complete,
            () -> answer.completeExceptionally(new java.io.IOException("File dialog"))));
        try {
            Path path = answer.join();
            return path == null ? null : path.toString();
        } catch (java.util.concurrent.CompletionException error) {
            throw new java.io.IOException("File dialog unavailable");
        }
    }

    private static void show(String title, boolean pictures, Consumer<Path> done, Runnable failed) {
        if (!showing.compareAndSet(false, true)) {done.accept(null);return;}
        Minecraft mc = Minecraft.getInstance();
        var request = new Request(done, failed);
        current = request;
        try {
            request.properties = SDLProperties.SDL_CreateProperties();
            SDLProperties.SDL_SetStringProperty(request.properties, SDLDialog.SDL_PROP_FILE_DIALOG_TITLE_STRING, title);
            SDLProperties.SDL_SetPointerProperty(request.properties, SDLDialog.SDL_PROP_FILE_DIALOG_WINDOW_POINTER, mc.getWindow().handle());
            if (pictures) {
                request.name = MemoryUtil.memUTF8("PNG or JPEG");
                request.pattern = MemoryUtil.memUTF8("png;jpg;jpeg");
                request.filters = SDL_DialogFileFilter.malloc(1);
                request.filters.get(0).name(request.name).pattern(request.pattern);
                SDLProperties.SDL_SetPointerProperty(request.properties, SDLDialog.SDL_PROP_FILE_DIALOG_FILTERS_POINTER, request.filters.address());
                SDLProperties.SDL_SetNumberProperty(request.properties, SDLDialog.SDL_PROP_FILE_DIALOG_NFILTERS_NUMBER, 1);
            }
            if (callback == null) callback = SDL_DialogFileCallback.create(FilePicker::answered);
            SDLDialog.SDL_ShowFileDialogWithProperties(SDLDialog.SDL_FILEDIALOG_OPENFILE, callback, MemoryUtil.NULL, request.properties);
        } catch (LinkageError | RuntimeException error) {
            request.free();
            showing.set(false);
            failed.run();
        }
    }

    /** Runs on SDL's dialog thread. The list only lives for this call: null is an error, empty a cancel. */
    private static void answered(long user, long files, int filter) {
        Request request = current;
        boolean error = files == MemoryUtil.NULL;
        long first = error ? MemoryUtil.NULL : MemoryUtil.memGetAddress(files);
        String name = first == MemoryUtil.NULL ? null : MemoryUtil.memUTF8(first);
        Minecraft.getInstance().execute(() -> {
            request.free();
            showing.set(false);
            if (error) request.failed.run();
            else request.done.accept(name == null ? null : Path.of(name));
        });
    }

    /** Never freed: SDL's thread may still be returning through it when the answer is handled. */
    private static SDL_DialogFileCallback callback;
    private static volatile Request current;

    /** Native memory SDL may read until it has answered. */
    private static final class Request {
        final Consumer<Path> done;
        final Runnable failed;
        SDL_DialogFileFilter.Buffer filters;
        java.nio.ByteBuffer name, pattern;
        int properties;

        Request(Consumer<Path> done, Runnable failed) {
            this.done = done;
            this.failed = failed;
        }

        void free() {
            if (properties != 0) SDLProperties.SDL_DestroyProperties(properties);
            if (filters != null) filters.free();
            MemoryUtil.memFree(name);
            MemoryUtil.memFree(pattern);
        }
    }
}
