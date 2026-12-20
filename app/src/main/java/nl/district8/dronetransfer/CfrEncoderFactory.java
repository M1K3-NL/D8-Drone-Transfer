package nl.district8.dronetransfer;

import android.content.Context;
import android.media.metrics.LogSessionId;
import androidx.media3.common.Format;
import androidx.media3.transformer.Codec;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.ExportException;

final class CfrEncoderFactory implements Codec.EncoderFactory {
    private final DefaultEncoderFactory delegate;

    CfrEncoderFactory(Context context) {
        delegate = new DefaultEncoderFactory.Builder(context)
                .setEnableFormatFallback(false)
                .build();
    }

    @Override public Codec createForAudioEncoding(Format format, LogSessionId logSessionId) throws ExportException {
        return delegate.createForAudioEncoding(format, logSessionId);
    }

    @Override public Codec createForVideoEncoding(Format format, LogSessionId logSessionId) throws ExportException {
        return delegate.createForVideoEncoding(format.buildUpon().setFrameRate(25f).build(), logSessionId);
    }

    @Override public boolean videoNeedsEncoding() {
        return true;
    }
}
