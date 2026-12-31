package com.jcarr.sleepwake;

import android.content.Context;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAKeyGenParameterSpec;

/**
 * Talks to this device's own ADB (Network debugging, port 5555) over
 * localhost only. It never connects to any other device.
 */
final class AdbClient implements Closeable {

    /** The device has not approved Power Nap yet. */
    static final class NotApproved extends IOException {
        NotApproved() {
            super("not approved");
        }
    }

    private static final int CNXN = 0x4e584e43;
    private static final int AUTH = 0x48545541;
    private static final int OPEN = 0x4e45504f;
    private static final int OKAY = 0x59414b4f;
    private static final int WRTE = 0x45545257;
    private static final int CLSE = 0x45534c43;

    private static final int CONNECT_MS = 2_000;
    private static final int REPLY_MS = 10_000;
    private static final int APPROVE_MS = 300_000;
    private static final int MAX_DATA = 4096;
    private static final int PUBLIC_EXPONENT = 65537;

    /** ASN.1 header for a SHA-1 digest; ADB signs its 20-byte token as one. */
    private static final byte[] SHA1_HEADER = {
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};

    private final Socket socket = new Socket();
    private DataInputStream in;
    private OutputStream out;
    private int command;
    private int arg0;
    private byte[] data;
    private int nextId = 1;

    /**
     * Connects. With mayAsk, an unapproved device shows its "Allow debugging?"
     * message and this waits for the answer; otherwise it throws NotApproved.
     */
    static AdbClient connect(Context context, boolean mayAsk) throws Exception {
        AdbClient client = new AdbClient();
        try {
            client.open(loadKey(context), mayAsk);
            return client;
        } catch (Exception e) {
            client.close();
            throw e;
        }
    }

    private void open(RSAPrivateKey key, boolean mayAsk) throws Exception {
        socket.connect(new InetSocketAddress("127.0.0.1", 5555), CONNECT_MS);
        socket.setSoTimeout(REPLY_MS);
        socket.setTcpNoDelay(true);
        in = new DataInputStream(socket.getInputStream());
        out = socket.getOutputStream();
        send(CNXN, 0x01000000, MAX_DATA, text("host::power-nap"));
        boolean signed = false;
        while (true) {
            receive();
            if (command == CNXN) {
                socket.setSoTimeout(REPLY_MS);
                return;
            }
            if (command != AUTH || arg0 != 1) {
                throw new IOException("unexpected reply");
            }
            if (!signed) {
                signed = true;
                Signature signature = Signature.getInstance("NONEwithRSA");
                signature.initSign(key);
                signature.update(SHA1_HEADER);
                signature.update(data);
                send(AUTH, 2, 0, signature.sign());
            } else if (mayAsk) {
                mayAsk = false;
                socket.setSoTimeout(APPROVE_MS);
                send(AUTH, 3, 0, text(publicKey(key)));
            } else {
                throw new NotApproved();
            }
        }
    }

    /** Runs one shell command and returns what it printed. */
    String shell(String line) throws IOException {
        int id = nextId++;
        send(OPEN, id, 0, text("shell:" + line));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        while (true) {
            receive();
            if (command == WRTE) {
                output.write(data);
                send(OKAY, id, arg0, new byte[0]);
            } else if (command == CLSE) {
                send(CLSE, id, arg0, new byte[0]);
                return output.toString("UTF-8");
            } else if (command != OKAY) {
                throw new IOException("unexpected reply");
            }
        }
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private void send(int cmd, int a0, int a1, byte[] payload) throws IOException {
        int sum = 0;
        for (byte b : payload) {
            sum += b & 0xff;
        }
        ByteBuffer packet = ByteBuffer.allocate(24 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        packet.putInt(cmd).putInt(a0).putInt(a1).putInt(payload.length).putInt(sum).putInt(~cmd);
        packet.put(payload);
        out.write(packet.array());
        out.flush();
    }

    private void receive() throws IOException {
        byte[] header = new byte[24];
        in.readFully(header);
        ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        command = buffer.getInt();
        arg0 = buffer.getInt();
        buffer.getInt();
        int length = buffer.getInt();
        if (length < 0 || length > 1 << 20) {
            throw new IOException("bad reply");
        }
        data = new byte[length];
        in.readFully(data);
    }

    private static byte[] text(String s) {
        return (s + "\0").getBytes(StandardCharsets.UTF_8);
    }

    /** Power Nap's own key, made on first use and kept in its private storage. */
    private static synchronized RSAPrivateKey loadKey(Context context) throws Exception {
        File file = new File(context.getFilesDir(), "adb_key");
        if (file.length() == 0) {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(new RSAKeyGenParameterSpec(
                    2048, BigInteger.valueOf(PUBLIC_EXPONENT)));
            byte[] made = generator.generateKeyPair().getPrivate().getEncoded();
            File temp = new File(context.getFilesDir(), "adb_key.tmp");
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                stream.write(made);
            }
            if (!temp.renameTo(file)) {
                throw new IOException("could not save key");
            }
        }
        byte[] encoded = new byte[(int) file.length()];
        try (DataInputStream stream = new DataInputStream(new FileInputStream(file))) {
            stream.readFully(encoded);
        }
        return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(encoded));
    }

    /** The public key in the layout ADB expects. */
    private static String publicKey(RSAPrivateKey key) {
        BigInteger n = key.getModulus();
        BigInteger word = BigInteger.ONE.shiftLeft(32);
        ByteBuffer buffer = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(64);
        buffer.putInt(word.subtract(n.modInverse(word)).intValue());
        putLittleEndian(buffer, n);
        putLittleEndian(buffer, BigInteger.ONE.shiftLeft(4096).mod(n));
        buffer.putInt(PUBLIC_EXPONENT);
        return Base64.encodeToString(buffer.array(), Base64.NO_WRAP) + " power-nap@this-device";
    }

    private static void putLittleEndian(ByteBuffer buffer, BigInteger value) {
        for (int i = 0; i < 64; i++) {
            buffer.putInt(value.shiftRight(32 * i).intValue());
        }
    }
}
