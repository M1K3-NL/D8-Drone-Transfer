package nl.district8.dronetransfer;

import android.content.Context;
import androidx.media3.common.GlObjectsProvider;
import androidx.media3.common.GlTextureInfo;
import androidx.media3.effect.GlEffect;
import androidx.media3.effect.GlShaderProgram;
import androidx.media3.effect.PassthroughShaderProgram;

final class CfrEffect implements GlEffect {
    private final long durationUs;

    CfrEffect(long durationUs) {
        this.durationUs = durationUs;
    }

    @Override public GlShaderProgram toGlShaderProgram(Context context, boolean useHdr) {
        return new PassthroughShaderProgram() {
            private final CfrTimeline timeline = new CfrTimeline(durationUs);

            @Override public void queueInputFrame(GlObjectsProvider provider, GlTextureInfo texture, long timeUs) {
                try {
                    long outputTimeUs = timeline.select(timeUs);
                    if (outputTimeUs == CfrTimeline.DROP) {
                        getInputListener().onInputFrameProcessed(texture);
                        getInputListener().onReadyToAcceptInputFrame();
                    } else {
                        super.queueInputFrame(provider, texture, outputTimeUs);
                    }
                } catch (RuntimeException error) {
                    onError(error);
                }
            }

            @Override public void flush() {
                timeline.reset();
                super.flush();
            }
        };
    }

    @Override public boolean isNoOp(int width, int height) {
        return false;
    }
}
