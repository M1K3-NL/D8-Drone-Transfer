package nl.district8.dronetransfer;

import android.content.Context;
import android.net.Uri;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;

@RunWith(AndroidJUnit4.class)
public class CfrEngineTest {
    @Test public void encodes2997ToTrueCfr() throws Exception {
        convert("source2997.mp4", "verified2997.mp4");
    }

    @Test public void encodes60ToTrueCfr() throws Exception {
        convert("source60.mp4", "verified60.mp4");
    }

    private void convert(String inputName, String outputName) throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File input = new File(context.getCacheDir(), inputName);
        File output = new File(context.getFilesDir(), outputName);
        if (output.exists()) output.delete();
        try (InputStream stream = InstrumentationRegistry.getInstrumentation().getContext().getAssets().open(inputName);
             FileOutputStream destination = new FileOutputStream(input)) {
            byte[] buffer = new byte[65536];
            int length;
            while ((length = stream.read(buffer)) != -1) destination.write(buffer, 0, length);
        }
        Uri uri = Uri.fromFile(input);
        CfrVerifier.VideoInfo source = CfrVerifier.inspect(context, uri);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        AtomicReference<Transformer> transformer = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            try {
                Transformer instance = CfrEngine.transformer(context, source, new Transformer.Listener() {
                    @Override public void onCompleted(Composition composition, ExportResult result) {
                        finished.countDown();
                    }

                    @Override public void onError(Composition composition, ExportResult result, ExportException exception) {
                        error.set(exception);
                        finished.countDown();
                    }
                });
                transformer.set(instance);
                instance.start(CfrEngine.edit(uri, source), output.getAbsolutePath());
            } catch (Throwable exception) {
                error.set(exception);
                finished.countDown();
            }
        });
        if (!finished.await(180, TimeUnit.SECONDS)) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                if (transformer.get() != null) transformer.get().cancel();
            });
            throw new AssertionError("Conversie-timeout");
        }
        assertNull(String.valueOf(error.get()), error.get());
        assertTrue(CfrVerifier.verify(output, source).contains("25 fps"));
    }
}
