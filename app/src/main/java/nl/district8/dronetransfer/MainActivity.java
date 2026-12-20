package nl.district8.dronetransfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.InAppMp4Muxer;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@UnstableApi
public class MainActivity extends Activity {
    private static final int PICK_VIDEOS = 201;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService uploader = Executors.newSingleThreadExecutor();
    private final ArrayDeque<VideoJob> queue = new ArrayDeque<>();
    private final List<String> messages = new ArrayList<>();
    private SecureStore settings;
    private TextView status;
    private TextView logView;
    private Button selectButton;
    private CheckBox uploadAfterConvert;
    private Transformer activeTransformer;
    private VideoJob activeJob;
    private boolean working;
    private boolean destroyed;
    private final Runnable progressTick = new Runnable() {
        @Override public void run() {
            if (activeTransformer != null && !destroyed) {
                ProgressHolder progress = new ProgressHolder();
                int state = activeTransformer.getProgress(progress);
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    status.setText("Converteren: " + activeJob.name + " – " + progress.progress + "%");
                }
                handler.postDelayed(this, 500);
            }
        }
    };

    private static final class VideoJob {
        final Uri uri;
        final String name;
        VideoJob(Uri uri, String name) { this.uri = uri; this.name = name; }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        settings = new SecureStore(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(34, 30, 34, 30);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        TextView header = new TextView(this);
        header.setText("D8 Drone Transfer");
        header.setTextSize(25);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(header);
        label(root, "DJI video naar H.264 MP4 · 25 fps", 15);
        label(root, "Bestanden eerst met DJI Fly naar de telefoon downloaden.", 14);

        Button ftpButton = new Button(this);
        ftpButton.setText("FTP verbinding instellen");
        root.addView(ftpButton);
        ftpButton.setOnClickListener(v -> showFtpDialog());

        uploadAfterConvert = new CheckBox(this);
        uploadAfterConvert.setText("Na conversie automatisch uploaden");
        uploadAfterConvert.setChecked(getPreferences(MODE_PRIVATE).getBoolean("auto_upload", true));
        uploadAfterConvert.setOnCheckedChangeListener((button, checked) -> getPreferences(MODE_PRIVATE).edit().putBoolean("auto_upload", checked).apply());
        root.addView(uploadAfterConvert);

        selectButton = new Button(this);
        selectButton.setText("Video's selecteren");
        root.addView(selectButton);
        selectButton.setOnClickListener(v -> chooseVideos());

        status = label(root, "Gereed om video’s te verwerken", 17);
        logView = label(root, "", 13);
        log("App gestart");
    }

    private TextView label(LinearLayout root, String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setPadding(0, 14, 0, 14);
        root.addView(view);
        return view;
    }

    private EditText field(String hint, String value, int type) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setHint(hint);
        edit.setText(value);
        edit.setInputType(type);
        return edit;
    }

    private void showFtpDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(25, 6, 25, 0);
        EditText host = field("Serveradres", settings.host(), android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        EditText port = field("Poort", String.valueOf(settings.port()), android.text.InputType.TYPE_CLASS_NUMBER);
        EditText user = field("Gebruikersnaam", settings.username(), android.text.InputType.TYPE_CLASS_TEXT);
        EditText password = field("Wachtwoord", "", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText folder = field("Bestaande FTP-doelmap (optioneel)", settings.folder(), android.text.InputType.TYPE_CLASS_TEXT);
        form.addView(host);
        form.addView(port);
        form.addView(user);
        form.addView(password);
        form.addView(folder);
        ScrollView container = new ScrollView(this);
        container.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("FTP-instellingen")
                .setView(container)
                .setNegativeButton("Annuleren", null)
                .setPositiveButton("Opslaan", null)
                .create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
            String hostValue = host.getText().toString().trim();
            String portValue = port.getText().toString().trim();
            String userValue = user.getText().toString().trim();
            String folderValue = folder.getText().toString().trim();
            if (hostValue.isEmpty() || hostValue.contains("/") || hostValue.contains(":") || hostValue.contains(" ") || userValue.isEmpty()) {
                Toast.makeText(this, "Vul een geldig serveradres en gebruikersnaam in", Toast.LENGTH_LONG).show();
                return;
            }
            int portNumber;
            try {
                portNumber = Integer.parseInt(portValue);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Ongeldige FTP-poort", Toast.LENGTH_LONG).show();
                return;
            }
            if (portNumber < 1 || portNumber > 65535) {
                Toast.makeText(this, "FTP-poort moet tussen 1 en 65535 liggen", Toast.LENGTH_LONG).show();
                return;
            }
            try {
                String savedPassword = password.getText().length() == 0 ? settings.password() : password.getText().toString();
                if (savedPassword.isEmpty()) {
                    Toast.makeText(this, "Vul een wachtwoord in", Toast.LENGTH_LONG).show();
                    return;
                }
                settings.save(hostValue, portNumber, userValue, savedPassword, folderValue);
                log("FTP-instellingen opgeslagen");
                dialog.dismiss();
            } catch (Exception e) {
                log("Opslaan mislukt: " + safeMessage(e));
            }
        }));
        dialog.show();
    }

    private void chooseVideos() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_VIDEOS);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_VIDEOS || resultCode != RESULT_OK || data == null) return;
        List<Uri> selected = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) selected.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) {
            selected.add(data.getData());
        }
        for (Uri uri : selected) {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) { }
            String name = fileName(uri);
            if (!name.toLowerCase(Locale.ROOT).endsWith(".mp4")) {
                log("Overgeslagen: " + name + " (alleen MP4)");
                continue;
            }
            queue.add(new VideoJob(uri, name));
        }
        log(queue.size() + " video('s) in de wachtrij");
        if (!working) startNext();
    }

    private String fileName(Uri uri) {
        String result = null;
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) result = cursor.getString(0);
        } catch (Exception ignored) { }
        if (result == null || result.isEmpty()) result = "DJI_VIDEO.mp4";
        return result.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
    }

    private void startNext() {
        if (destroyed) return;
        activeJob = queue.poll();
        if (activeJob == null) {
            working = false;
            activeTransformer = null;
            selectButton.setEnabled(true);
            status.setText("Wachtrij afgerond");
            log("Wachtrij afgerond");
            return;
        }
        working = true;
        selectButton.setEnabled(false);
        File outputDirectory = getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES);
        if (outputDirectory == null) {
            log("Geen opslaglocatie beschikbaar");
            startNext();
            return;
        }
        if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
            log("Opslagmap kon niet worden gemaakt");
            startNext();
            return;
        }
        String base = activeJob.name.substring(0, activeJob.name.length() - 4);
        File output = new File(outputDirectory, base + "_25fps.mp4");
        int suffix = 2;
        while (output.exists()) output = new File(outputDirectory, base + "_25fps_" + (suffix++) + ".mp4");
        final File target = output;
        log("Converteren: " + activeJob.name);
        status.setText("Converteren: " + activeJob.name);
        try {
            CfrVerifier.VideoInfo source = CfrVerifier.inspect(this, activeJob.uri);
            log(String.format(Locale.ROOT, "Bron: %dx%d, %s, %.3f s; doel: %d frames op 25 fps CFR",
                    source.displayWidth(), source.displayHeight(), source.mime, source.durationUs / 1_000_000.0,
                    CfrTimeline.frameCount(source.durationUs)));
            EditedMediaItem edited = new EditedMediaItem.Builder(MediaItem.fromUri(activeJob.uri))
                    .setEffects(new Effects(Collections.emptyList(), Collections.singletonList(new CfrEffect(source.durationUs))))
                    .build();
            activeTransformer = new Transformer.Builder(this)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setEncoderFactory(new DefaultEncoderFactory.Builder(this).setEnableFormatFallback(false).build())
                    .setMuxerFactory(new InAppMp4Muxer.Factory().setVideoDurationUs(CfrTimeline.frameCount(source.durationUs) * CfrTimeline.INTERVAL_US))
                    .addListener(new Transformer.Listener() {
                        @Override public void onCompleted(Composition composition, ExportResult result) {
                            stopProgress();
                            activeTransformer = null;
                            log("Video-encoder: " + result.videoEncoderName);
                            status.setText("25 fps CFR verifiëren: " + target.getName());
                            uploader.execute(() -> {
                                String verification;
                                try {
                                    verification = CfrVerifier.verify(target, source);
                                } catch (Exception exception) {
                                    String error = safeMessage(exception);
                                    target.delete();
                                    handler.post(() -> {
                                        if (destroyed) return;
                                        log("CFR-verificatie mislukt: " + error + ". Geen FTP-upload.");
                                        startNext();
                                    });
                                    return;
                                }
                                handler.post(() -> {
                                    if (destroyed) return;
                                    log(verification);
                                    log("Conversie voltooid: " + target.getName() + " (" + target.length() + " bytes)");
                                    if (uploadAfterConvert.isChecked()) upload(target);
                                    else startNext();
                                });
                            });
                        }

                        @Override public void onError(Composition composition, ExportResult result, ExportException exception) {
                            stopProgress();
                            activeTransformer = null;
                            log("Conversie mislukt voor " + activeJob.name + ": " + safeMessage(exception));
                            target.delete();
                            startNext();
                        }
                    })
                    .build();
            activeTransformer.start(edited, target.getAbsolutePath());
            handler.postDelayed(progressTick, 500);
        } catch (Exception exception) {
            stopProgress();
            activeTransformer = null;
            target.delete();
            log("Conversie kon niet starten: " + safeMessage(exception));
            startNext();
        }
    }

    private void upload(File file) {
        if (settings.host().isEmpty()) {
            log("FTP niet ingesteld. Bestand lokaal bewaard: " + file.getName());
            startNext();
            return;
        }
        status.setText("FTP-upload: " + file.getName());
        log("Upload gestart: " + file.getName());
        uploader.execute(() -> {
            String error = null;
            try {
                String password = settings.password();
                FtpUploader.upload(file, settings.host(), settings.port(), settings.username(), password, settings.folder(), (sent, total) -> {
                    int pct = total > 0 ? (int) Math.min(100, sent * 100 / total) : 0;
                    handler.post(() -> { if (!destroyed) status.setText("FTP-upload: " + file.getName() + " – " + pct + "%"); });
                });
            } catch (Exception e) {
                error = safeMessage(e);
            }
            final String result = error;
            handler.post(() -> {
                if (destroyed) return;
                if (result == null) log("FTP-upload voltooid: " + file.getName());
                else log("FTP-upload mislukt: " + result + ". Bestand lokaal bewaard: " + file.getName());
                startNext();
            });
        });
    }

    private void stopProgress() { handler.removeCallbacks(progressTick); }

    private String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }

    private void log(String message) {
        messages.add(new java.text.SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new java.util.Date()) + "  " + message);
        if (messages.size() > 100) messages.remove(0);
        if (logView != null) logView.setText(android.text.TextUtils.join("\n", messages));
    }

    @Override protected void onDestroy() {
        destroyed = true;
        stopProgress();
        if (activeTransformer != null) activeTransformer.cancel();
        uploader.shutdown();
        super.onDestroy();
    }
}
