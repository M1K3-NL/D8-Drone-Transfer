package nl.district8.dronetransfer;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

public final class FtpUploader {
    public interface Progress {
        void updated(long bytes, long total);
    }

    public static void upload(File file, String host, int port, String user, String password, String folder, Progress progress) throws IOException {
        FTPClient client = new FTPClient();
        String temporary = "d8-" + java.util.UUID.randomUUID() + ".uploading";
        boolean attempted = false;
        boolean published = false;
        try {
            client.setConnectTimeout(15000);
            client.setDefaultTimeout(15000);
            client.setDataTimeout(java.time.Duration.ofSeconds(45));
            client.connect(host, port);
            if (!FTPReply.isPositiveCompletion(client.getReplyCode())) throw new IOException("FTP-verbinding geweigerd: " + client.getReplyCode());
            if (!client.login(user, password)) throw new IOException("FTP-aanmelding mislukt");
            client.enterLocalPassiveMode();
            if (!client.setFileType(FTP.BINARY_FILE_TYPE)) throw new IOException("FTP-binaire modus mislukt");
            if (folder != null && !folder.trim().isEmpty()) {
                if (!client.changeWorkingDirectory(folder.trim())) throw new IOException("FTP-map bestaat niet of is niet toegankelijk");
            }
            client.setBufferSize(131072);
            if (remoteSize(client, file.getName()) >= 0) throw new IOException("Bestand bestaat al op de FTP-server: " + file.getName());
            attempted = true;
            try (FileInputStream input = new FileInputStream(file)) {
                org.apache.commons.net.io.CopyStreamListener listener = new org.apache.commons.net.io.CopyStreamAdapter() {
                    @Override public void bytesTransferred(long totalBytesTransferred, int bytesTransferred, long streamSize) {
                        progress.updated(totalBytesTransferred, file.length());
                    }
                };
                client.setCopyStreamListener(listener);
                if (!client.storeFile(temporary, input)) throw new IOException("FTP-upload mislukt: " + client.getReplyCode());
            }
            long actual = remoteSize(client, temporary);
            if (actual != file.length()) throw new IOException("FTP-groottecontrole: verwacht " + file.length() + " bytes, ontvangen " + (actual < 0 ? "onbekend" : actual + " bytes"));
            if (remoteSize(client, file.getName()) >= 0) throw new IOException("Bestand bestaat al op de FTP-server: " + file.getName());
            if (!client.rename(temporary, file.getName())) throw new IOException("FTP-hernoemen mislukt: " + client.getReplyCode());
            published = true;
        } finally {
            if (attempted && !published && client.isConnected()) {
                try { client.deleteFile(temporary); } catch (IOException ignored) { }
            }
            if (client.isConnected()) {
                try { client.logout(); } catch (IOException ignored) { }
                try { client.disconnect(); } catch (IOException ignored) { }
            }
        }
    }

    private static long remoteSize(FTPClient client, String name) throws IOException {
        int reply = client.sendCommand("SIZE", name);
        if (reply == 213) {
            String value = client.getReplyString().trim();
            try { return Long.parseLong(value.substring(4).trim()); }
            catch (RuntimeException ignored) { }
        }
        FTPFile entry = client.mlistFile(name);
        if (entry != null && entry.isFile()) return entry.getSize();
        FTPFile[] entries = client.listFiles(name);
        for (FTPFile file : entries) {
            if (file != null && file.isFile() && name.equals(file.getName())) return file.getSize();
        }
        return -1;
    }

    private FtpUploader() { }
}
