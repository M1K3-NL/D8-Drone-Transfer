package nl.district8.dronetransfer;

import android.content.Context;
import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.InAppMp4Muxer;
import androidx.media3.transformer.Transformer;
import java.util.Collections;

final class CfrEngine {
    static EditedMediaItem edit(Uri uri, CfrVerifier.VideoInfo source) {
        return new EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setEffects(new Effects(Collections.emptyList(), Collections.singletonList(new CfrEffect(source.durationUs))))
                .build();
    }

    static Transformer transformer(Context context, CfrVerifier.VideoInfo source, Transformer.Listener listener) {
        return new Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(new CfrEncoderFactory(context))
                .setMuxerFactory(new InAppMp4Muxer.Factory().setVideoDurationUs(CfrTimeline.frameCount(source.durationUs) * CfrTimeline.INTERVAL_US))
                .addListener(listener)
                .build();
    }
}
