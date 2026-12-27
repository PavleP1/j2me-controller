package com.pavlep1.j2mecontroller;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.Vector;
import javax.bluetooth.BluetoothStateException;
import javax.bluetooth.DataElement;
import javax.bluetooth.DeviceClass;
import javax.bluetooth.DiscoveryAgent;
import javax.bluetooth.DiscoveryListener;
import javax.bluetooth.LocalDevice;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.UUID;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.midlet.MIDlet;

/**
 * Bluetooth controller monitor for MIDP 2.0 / CLDC 1.1 phones with JSR-82.
 * Searches nearby devices for the Android bridge's Serial Port Profile service.
 */
public final class ControllerTester extends MIDlet implements DiscoveryListener {
    private Display display;
    private TesterCanvas canvas;
    private DiscoveryAgent agent;
    private final Vector devices = new Vector();
    private final Vector urls = new Vector();
    private StreamConnection connection;
    private InputStream input;
    private OutputStream output;
    private Thread reader;
    private boolean running;
    private boolean searching;
    private String status = "Ready - press Search";
    private String selectedName = "";
    private int buttons;
    private int lx, ly, rx, ry, lt, rt;
    private long lastPacket;
    private int page;

    private static final UUID SPP_UUID = new UUID("0000110100001000800000805F9B34FB", false);
    private static final int[] ATTRIBUTES = new int[] { 0x0100 };

    public void startApp() {
        if (display == null) {
            display = Display.getDisplay(this);
            canvas = new TesterCanvas();
        }
        display.setCurrent(canvas);
        canvas.repaint();
    }

    public void pauseApp() {
    }

    public void destroyApp(boolean unconditional) {
        disconnect();
    }

    private void search() {
        if (searching) return;
        disconnect();
        devices.removeAllElements();
        urls.removeAllElements();
        searching = true;
        status = "Searching for Android bridge...";
        canvas.repaint();
        new Thread(new Runnable() {
            public void run() {
                try {
                    LocalDevice local = LocalDevice.getLocalDevice();
                    agent = local.getDiscoveryAgent();
                    agent.startInquiry(DiscoveryAgent.GIAC, ControllerTester.this);
                } catch (Exception e) {
                    searching = false;
                    status = "Bluetooth error: " + e.toString();
                    canvas.repaint();
                }
            }
        }).start();
    }

    public void deviceDiscovered(RemoteDevice device, DeviceClass deviceClass) {
        synchronized (devices) {
            devices.addElement(device);
        }
    }

    public void inquiryCompleted(int discType) {
        status = "Found " + devices.size() + " device(s). Looking for bridge...";
        canvas.repaint();
        if (devices.size() == 0) {
            searching = false;
            status = "No devices found. Check Android Bluetooth.";
            canvas.repaint();
            return;
        }
        searchNextDevice(0);
    }

    private void searchNextDevice(final int index) {
        if (index >= devices.size()) {
            searching = false;
            status = "Bridge not found. Start Android server and retry.";
            canvas.repaint();
            return;
        }
        try {
            RemoteDevice device = (RemoteDevice) devices.elementAt(index);
            agent.searchServices(ATTRIBUTES, new UUID[] { SPP_UUID }, device, new DiscoveryListener() {
                public void deviceDiscovered(RemoteDevice d, DeviceClass c) {}
                public void inquiryCompleted(int t) {}
                public void servicesDiscovered(int transID, ServiceRecord[] records) {
                    if (records != null && records.length > 0) {
                        String url = records[0].getConnectionURL(ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false);
                        if (url != null) {
                            synchronized (urls) { urls.addElement(url); }
                            selectedName = safeName((RemoteDevice) devices.elementAt(index));
                        }
                    }
                }
                public void serviceSearchCompleted(int transID, int responseCode) {
                    if (urls.size() > 0) connectTo((String) urls.elementAt(0));
                    else searchNextDevice(index + 1);
                }
            });
        } catch (Exception e) {
            searchNextDevice(index + 1);
        }
    }

    private String safeName(RemoteDevice device) {
        try { return device.getFriendlyName(false); }
        catch (Exception e) { return device.getBluetoothAddress(); }
    }

    private void connectTo(final String url) {
        searching = false;
        status = "Connecting to " + selectedName + "...";
        canvas.repaint();
        new Thread(new Runnable() {
            public void run() {
                try {
                    connection = (StreamConnection) Connector.open(url);
                    input = connection.openInputStream();
                    output = connection.openOutputStream();
                    writeLine("HELLO|1|NOKIA-E72");
                    running = true;
                    status = "Connected - controller stream active";
                    canvas.repaint();
                    reader = new Thread(new Runnable() {
                        public void run() { readLoop(); }
                    });
                    reader.start();
                    new Thread(new Runnable() {
                        public void run() {
                            while (running) {
                                try { Thread.sleep(500); } catch (InterruptedException e) {}
                                if (running && lastPacket != 0 &&
                                    System.currentTimeMillis() - lastPacket > 2500) {
                                    buttons = 0;
                                    lx = ly = rx = ry = lt = rt = 0;
                                    status = "No controller data (stale)";
                                    canvas.repaint();
                                }
                            }
                        }
                    }).start();
                } catch (Exception e) {
                    status = "Connect failed: " + e.toString();
                    disconnect();
                    canvas.repaint();
                }
            }
        }).start();
    }

    private void readLoop() {
        StringBuffer line = new StringBuffer();
        try {
            while (running) {
                int b = input.read();
                if (b < 0) break;
                if (b == 10) {
                    parseLine(line.toString());
                    line.setLength(0);
                } else if (b != 13 && line.length() < 160) {
                    line.append((char) b);
                }
            }
        } catch (IOException e) {
            if (running) status = "Connection lost";
        }
        running = false;
        buttons = 0;
        lx = ly = rx = ry = lt = rt = 0;
        lastPacket = 0;
        closeStreams();
        canvas.repaint();
    }

    private void parseLine(String line) {
        if (!line.startsWith("STATE|")) return;
        try {
            String[] p = split(line);
            if (p.length < 9) return;
            buttons = (int) Long.parseLong(p[2], 16);
            lx = Integer.parseInt(p[3]);
            ly = Integer.parseInt(p[4]);
            rx = Integer.parseInt(p[5]);
            ry = Integer.parseInt(p[6]);
            lt = Integer.parseInt(p[7]);
            rt = Integer.parseInt(p[8]);
            lastPacket = System.currentTimeMillis();
            canvas.repaint();
        } catch (Exception e) {
            status = "Bad STATE packet";
        }
    }

    private String[] split(String value) {
        Vector parts = new Vector();
        int start = 0;
        int pos;
        while ((pos = value.indexOf('|', start)) >= 0) {
            parts.addElement(value.substring(start, pos));
            start = pos + 1;
        }
        parts.addElement(value.substring(start));
        String[] result = new String[parts.size()];
        parts.copyInto(result);
        return result;
    }

    private void writeLine(String value) throws IOException {
        if (output == null) return;
        output.write(value.getBytes("US-ASCII"));
        output.write(13);
        output.write(10);
        output.flush();
    }

    private void disconnect() {
        running = false;
        closeStreams();
        try { if (connection != null) connection.close(); } catch (Exception e) {}
        connection = null;
    }

    private void closeStreams() {
        try { if (input != null) input.close(); } catch (Exception e) {}
        try { if (output != null) output.close(); } catch (Exception e) {}
        input = null;
        output = null;
    }

    private boolean bit(int n) {
        return (buttons & (1 << n)) != 0;
    }

    private final class TesterCanvas extends Canvas {
        private Font font = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL);
        private Font bold = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_SMALL);

        protected void paint(Graphics g) {
            int w = getWidth();
            int y = 4;
            g.setColor(12, 20, 32);
            g.fillRect(0, 0, w, getHeight());
            g.setColor(80, 190, 255);
            g.setFont(bold);
            g.drawString("J2ME CONTROLLER TEST", 4, y, Graphics.TOP | Graphics.LEFT);
            y += 18;
            g.setColor(230, 235, 245);
            g.setFont(font);
            g.drawString(status, 4, y, Graphics.TOP | Graphics.LEFT);
            y += 17;
            if (page == 0) {
                drawStick(g, 8, y + 8, "LEFT", lx, ly);
                drawStick(g, w / 2 + 4, y + 8, "RIGHT", rx, ry);
                y += 88;
                g.drawString("LT: " + lt + "     RT: " + rt, 8, y, Graphics.TOP | Graphics.LEFT);
                y += 20;
                g.drawString("A:" + on(0) + " B:" + on(1) + " X:" + on(2) + " Y:" + on(3), 8, y, Graphics.TOP | Graphics.LEFT);
                y += 16;
                g.drawString("LB:" + on(4) + " RB:" + on(5) + " VIEW:" + on(6) + " MENU:" + on(7), 8, y, Graphics.TOP | Graphics.LEFT);
                y += 16;
                g.drawString("L3:" + on(8) + " R3:" + on(9), 8, y, Graphics.TOP | Graphics.LEFT);
                y += 16;
                g.drawString("D-pad U:" + on(10) + " D:" + on(11) + " L:" + on(12) + " R:" + on(13), 8, y, Graphics.TOP | Graphics.LEFT);
                y += 18;
                g.drawString("SHARE:" + on(14) + " HOME:" + on(15), 8, y, Graphics.TOP | Graphics.LEFT);
            } else {
                g.drawString("Protocol: ASCII line v1", 8, y, Graphics.TOP | Graphics.LEFT); y += 18;
                g.drawString("Sticks: -1000 .. +1000", 8, y, Graphics.TOP | Graphics.LEFT); y += 18;
                g.drawString("Triggers: 0 .. 1000", 8, y, Graphics.TOP | Graphics.LEFT); y += 18;
                g.drawString("State refresh: 20 Hz", 8, y, Graphics.TOP | Graphics.LEFT); y += 18;
                g.drawString("Last packet: " + (lastPacket == 0 ? "never" : (System.currentTimeMillis() - lastPacket) + " ms ago"), 8, y, Graphics.TOP | Graphics.LEFT);
            }
            g.setColor(80, 190, 255);
            g.drawString("Search", 4, getHeight() - 18, Graphics.BOTTOM | Graphics.LEFT);
            g.drawString("Page", w / 2, getHeight() - 18, Graphics.BOTTOM | Graphics.HCENTER);
            g.drawString("Exit", w - 4, getHeight() - 18, Graphics.BOTTOM | Graphics.RIGHT);
        }

        private String on(int n) { return bit(n) ? "*" : "-"; }

        private void drawStick(Graphics g, int x, int y, String label, int vx, int vy) {
            g.setColor(230, 235, 245);
            g.drawString(label, x, y - 8, Graphics.TOP | Graphics.LEFT);
            int cx = x + 34, cy = y + 34;
            g.setColor(90, 110, 135);
            g.drawRect(cx - 25, cy - 25, 50, 50);
            g.drawLine(cx - 25, cy, cx + 25, cy);
            g.drawLine(cx, cy - 25, cx, cy + 25);
            g.setColor(80, 190, 255);
            g.fillArc(cx + (vx * 22 / 1000) - 4, cy + (vy * 22 / 1000) - 4, 8, 8, 0, 360);
            g.setColor(230, 235, 245);
            g.drawString(vx + "," + vy, x, cy + 29, Graphics.TOP | Graphics.LEFT);
        }

        protected void keyPressed(int keyCode) {
            int action = getGameAction(keyCode);
            if (keyCode == -6 || action == FIRE) search();
            else if (keyCode == -5 || action == RIGHT) notifyDestroyed();
            else if (action == LEFT || action == UP || action == DOWN) {
                page = 1 - page;
                repaint();
            }
        }
    }
}
