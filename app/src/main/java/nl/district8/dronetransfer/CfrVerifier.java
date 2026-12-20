package nl.district8.dronetransfer;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

final class CfrVerifier {
    static final class VideoInfo {
        final int width;
        final int height;
        final int rotation;
        final long durationUs;
        final String mime;

        VideoInfo(MediaFormat format) throws IOException {
            width = format.getInteger(MediaFormat.KEY_WIDTH);
            height = format.getInteger(MediaFormat.KEY_HEIGHT);
            rotation = format.containsKey(MediaFormat.KEY_ROTATION) ? format.getInteger(MediaFormat.KEY_ROTATION) : 0;
            durationUs = format.containsKey(MediaFormat.KEY_DURATION) ? format.getLong(MediaFormat.KEY_DURATION) : 0;
            mime = format.getString(MediaFormat.KEY_MIME);
            if (durationUs <= 0 || width <= 0 || height <= 0) throw new IOException("Ongeldige videogegevens");
        }

        int displayWidth() { return rotation % 180 == 0 ? width : height; }
        int displayHeight() { return rotation % 180 == 0 ? height : width; }
    }

    static VideoInfo inspect(Context context, Uri uri) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(context, uri, null);
            return new VideoInfo(extractor.getTrackFormat(findVideo(extractor)));
        } finally {
            extractor.release();
        }
    }

    static String verify(File file, VideoInfo source) throws IOException {
        if (!file.isFile() || file.length() == 0) throw new IOException("Leeg uitvoerbestand");
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(file.getAbsolutePath());
            int track = findVideo(extractor);
            MediaFormat format = extractor.getTrackFormat(track);
            VideoInfo output = new VideoInfo(format);
            if (!"video/avc".equals(output.mime)) throw new IOException("Uitvoer is geen H.264");
            if (output.displayWidth() != source.displayWidth() || output.displayHeight() != source.displayHeight()) {
                throw new IOException("Resolutie gewijzigd: " + output.displayWidth() + "x" + output.displayHeight());
            }
            long expectedFrames = CfrTimeline.frameCount(source.durationUs);
            extractor.selectTrack(track);
            ArrayList<Long> timestamps = new ArrayList<>();
            while (extractor.getSampleTrackIndex() >= 0) {
                timestamps.add(extractor.getSampleTime());
                if (timestamps.size() > expectedFrames) throw new IOException("Te veel videoframes voor 25 fps CFR");
                if (!extractor.advance()) break;
            }
            if (timestamps.size() != expectedFrames) {
                throw new IOException("Onjuist aantal frames: " + timestamps.size() + " in plaats van " + expectedFrames);
            }
            Collections.sort(timestamps);
            if (timestamps.get(0) != 0L) throw new IOException("Video begint niet op timestamp 0");
            for (int i = 1; i < timestamps.size(); i++) {
                long interval = timestamps.get(i) - timestamps.get(i - 1);
                if (interval != CfrTimeline.INTERVAL_US) {
                    throw new IOException("Frame " + i + ": interval " + interval + " µs in plaats van 40000 µs");
                }
            }
            long expectedDuration = expectedFrames * CfrTimeline.INTERVAL_US;
            if (Math.abs(output.durationUs - expectedDuration) > 1L) {
                throw new IOException("Videoduur " + output.durationUs + " µs in plaats van " + expectedDuration + " µs");
            }
            return String.format(Locale.ROOT, "CFR geverifieerd: 25 fps, 40 ms, %d frames, %dx%d, %.3f s (bron %.3f s)",
                    expectedFrames, output.displayWidth(), output.displayHeight(), output.durationUs / 1_000_000.0, source.durationUs / 1_000_000.0);
        } finally {
            extractor.release();
        }
    }

    private static int findVideo(MediaExtractor extractor) throws IOException {
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            String mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("video/")) return i;
        }
        throw new IOException("Geen videospoor gevonden");
    }
}
