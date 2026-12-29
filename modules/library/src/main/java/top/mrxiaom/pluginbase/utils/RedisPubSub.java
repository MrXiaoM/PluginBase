/*
 * MIT License
 *
 * Copyright (c) 2021-2023, Redis, inc.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package top.mrxiaom.pluginbase.utils;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * 无第三方依赖的 Redis 文本消息发布订阅工具，使用 UTF-8 和明文 TCP（RESP2）。
 * 发布与订阅使用独立连接；这些方法会阻塞，不应在 Bukkit 主线程调用。
 */
public final class RedisPubSub {
    private static final int TIMEOUT_MILLIS = 5000;
    private static final int MAX_LINE_BYTES = 8192;
    private static final int MAX_BULK_BYTES = 16 * 1024 * 1024;

    private final String host;
    private final int port;
    private final String username;
    private final String password;

    public RedisPubSub(String host, int port) {
        this(host, port, null, null);
    }

    public RedisPubSub(String host, int port, String username, String password) {
        this.host = Objects.requireNonNull(host, "host");
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Redis 端口必须在 1 到 65535 之间");
        }
        if (username != null && password == null) {
            throw new IllegalArgumentException("指定 Redis 用户名时，也必须提供密码");
        }
        this.port = port;
        this.username = username;
        this.password = password;
    }

    /**
     * 发布一条消息，返回 Redis 报告的接收数量。单条消息最多 16 MiB（UTF-8 编码后）。
     */
    public long publish(String channel, String message) throws IOException {
        try (Connection connection = openConnection()) {
            connection.send("PUBLISH", channel, message);
            return connection.readInteger();
        }
    }

    /**
     * 订阅指定频道，在当前线程分发回调，直到取消全部订阅、关闭订阅或发生错误。
     */
    public void subscribe(Subscriber subscriber, String... channels) throws IOException {
        listen(subscriber, "SUBSCRIBE", channels);
    }

    /**
     * 按 Redis 的 glob 模式订阅，阻塞行为与 {@link #subscribe} 相同。
     */
    public void psubscribe(Subscriber subscriber, String... patterns) throws IOException {
        listen(subscriber, "PSUBSCRIBE", patterns);
    }

    private void listen(Subscriber subscriber, String command, String[] targets) throws IOException {
        Objects.requireNonNull(subscriber, "subscriber");
        requireTargets(targets);
        try (Connection connection = openConnection()) {
            connection.socket.setSoTimeout(0);
            subscriber.listen(connection, command, targets);
        }
    }

    private Connection openConnection() throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), TIMEOUT_MILLIS);
            socket.setSoTimeout(TIMEOUT_MILLIS);
            Connection connection = new Connection(socket);
            if (password != null) {
                if (username == null) {
                    connection.send("AUTH", password);
                } else {
                    connection.send("AUTH", username, password);
                }
                if (!"OK".equals(connection.readStatus())) {
                    throw new IOException("Redis 未确认认证成功");
                }
            }
            return connection;
        } catch (IOException | RuntimeException e) {
            try {
                socket.close();
            } catch (IOException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    private static void requireTargets(String[] targets) {
        if (targets.length == 0) {
            throw new IllegalArgumentException("必须指定至少一个 Redis 频道或模式");
        }
    }

    /**
     * 订阅回调由调用订阅方法的线程执行。一个实例不能同时用于多个订阅连接。
     * 收到订阅确认后，可以在回调中或其他线程调整订阅，也可调用 {@link #close()} 停止监听。
     */
    public abstract static class Subscriber implements Closeable {
        private volatile int subscribedChannels;
        private volatile Connection connection;

        public void onMessage(String channel, String message) {
        }

        public void onPMessage(String pattern, String channel, String message) {
        }

        public void onSubscribe(String channel, int count) {
        }

        public void onUnsubscribe(String channel, int count) {
        }

        public void onPSubscribe(String pattern, int count) {
        }

        public void onPUnsubscribe(String pattern, int count) {
        }

        public final void subscribe(String... channels) throws IOException {
            requireTargets(channels);
            activeConnection().send("SUBSCRIBE", channels);
        }

        public final void psubscribe(String... patterns) throws IOException {
            requireTargets(patterns);
            activeConnection().send("PSUBSCRIBE", patterns);
        }

        /** 不传频道时取消所有普通频道订阅。 */
        public final void unsubscribe(String... channels) throws IOException {
            activeConnection().send("UNSUBSCRIBE", channels);
        }

        /** 不传模式时取消所有模式订阅。 */
        public final void punsubscribe(String... patterns) throws IOException {
            activeConnection().send("PUNSUBSCRIBE", patterns);
        }

        public final boolean isSubscribed() {
            return subscribedChannels > 0;
        }

        /** 返回 Redis 最近确认的频道和模式订阅总数。 */
        public final int getSubscribedChannels() {
            return subscribedChannels;
        }

        /** 关闭当前订阅连接，唤醒正在等待 Redis 消息的线程。 */
        @Override
        public final void close() throws IOException {
            Connection active = connection;
            if (active != null) {
                active.close();
            }
        }

        private Connection activeConnection() {
            Connection active = connection;
            if (active == null) {
                throw new IllegalStateException("没有活动的 Redis 订阅连接");
            }
            return active;
        }

        private void listen(Connection active, String command, String[] targets) throws IOException {
            synchronized (this) {
                if (connection != null) {
                    throw new IllegalStateException("该订阅者已有活动的 Redis 订阅连接");
                }
                active.send(command, targets);
                connection = active;
            }
            try {
                do {
                    try {
                        active.readType('*');
                        dispatchReply(active);
                    } catch (IOException e) {
                        if (!active.socket.isClosed()) {
                            throw e;
                        }
                        return;
                    }
                } while (!active.socket.isClosed() && isSubscribed());
            } finally {
                synchronized (this) {
                    subscribedChannels = 0;
                    connection = null;
                }
            }
        }

        private void dispatchReply(Connection active) throws IOException {
            long size = active.readNumber();
            if (size != 3 && size != 4) {
                throw new IOException("无效的 Redis 订阅消息长度：" + size);
            }
            String type = active.readBulk();
            if (type == null || size != ("pmessage".equals(type) ? 4 : 3)) {
                throw new IOException("无效的 Redis 订阅消息类型或长度");
            }
            String target = active.readBulk();
            switch (type) {
                case "message":
                    onMessage(target, active.readBulk());
                    break;
                case "pmessage":
                    onPMessage(target, active.readBulk(), active.readBulk());
                    break;
                case "subscribe":
                    onSubscribe(target, updateCount(active));
                    break;
                case "unsubscribe":
                    onUnsubscribe(target, updateCount(active));
                    break;
                case "psubscribe":
                    onPSubscribe(target, updateCount(active));
                    break;
                case "punsubscribe":
                    onPUnsubscribe(target, updateCount(active));
                    break;
                default:
                    throw new IOException("未知的 Redis 订阅消息类型：" + type);
            }
        }

        private int updateCount(Connection active) throws IOException {
            long count = active.readInteger();
            if (count < 0 || count > Integer.MAX_VALUE) {
                throw new IOException("无效的 Redis 订阅数量：" + count);
            }
            subscribedChannels = (int) count;
            return subscribedChannels;
        }
    }

    private static final class Connection implements Closeable {
        private final Socket socket;
        private final DataInputStream input;
        private final BufferedOutputStream output;

        private Connection(Socket socket) throws IOException {
            this.socket = socket;
            input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            output = new BufferedOutputStream(socket.getOutputStream());
        }

        private synchronized void send(String command, String... args) throws IOException {
            byte[][] encoded = new byte[args.length][];
            for (int i = 0; i < args.length; i++) {
                encoded[i] = Objects.requireNonNull(args[i], "Redis 命令参数").getBytes(StandardCharsets.UTF_8);
                if (encoded[i].length > MAX_BULK_BYTES) {
                    throw new IllegalArgumentException("Redis 命令参数超过 16 MiB");
                }
            }
            try {
                writeAscii("*" + (encoded.length + 1) + "\r\n");
                writeBulk(command.getBytes(StandardCharsets.US_ASCII));
                for (byte[] arg : encoded) {
                    writeBulk(arg);
                }
                output.flush();
            } catch (IOException e) {
                try {
                    close();
                } catch (IOException closeError) {
                    e.addSuppressed(closeError);
                }
                throw e;
            }
        }

        private void writeBulk(byte[] value) throws IOException {
            writeAscii("$" + value.length + "\r\n");
            output.write(value);
            writeAscii("\r\n");
        }

        private void writeAscii(String value) throws IOException {
            output.write(value.getBytes(StandardCharsets.US_ASCII));
        }

        private void readType(int expected) throws IOException {
            int actual = input.readUnsignedByte();
            if (actual == '-') {
                throw new IOException("Redis 命令失败：" + readLine());
            }
            if (actual != expected) {
                throw new IOException("无效的 Redis 响应类型：" + actual);
            }
        }

        private String readStatus() throws IOException {
            readType('+');
            return readLine();
        }

        private long readInteger() throws IOException {
            readType(':');
            return readNumber();
        }

        private long readNumber() throws IOException {
            String line = readLine();
            try {
                return Long.parseLong(line);
            } catch (NumberFormatException e) {
                throw new IOException("无效的 Redis 响应数字：" + line, e);
            }
        }

        private String readBulk() throws IOException {
            readType('$');
            long size = readNumber();
            if (size == -1) {
                return null;
            }
            if (size < 0 || size > MAX_BULK_BYTES) {
                throw new IOException("无效或超出 16 MiB 的 Redis 字符串长度：" + size);
            }
            byte[] value = new byte[(int) size];
            input.readFully(value);
            if (input.readUnsignedByte() != '\r' || input.readUnsignedByte() != '\n') {
                throw new IOException("无效的 Redis 字符串结束符");
            }
            return new String(value, StandardCharsets.UTF_8);
        }

        private String readLine() throws IOException {
            ByteArrayOutputStream line = new ByteArrayOutputStream();
            while (true) {
                int value = input.read();
                if (value == -1) {
                    throw new EOFException("Redis 在响应完成前关闭了连接");
                }
                if (value == '\r' && input.readUnsignedByte() == '\n') {
                    return new String(line.toByteArray(), StandardCharsets.UTF_8);
                }
                if (value == '\r' || value == '\n' || line.size() >= MAX_LINE_BYTES) {
                    throw new IOException("无效或过长的 Redis 响应行");
                }
                line.write(value);
            }
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
