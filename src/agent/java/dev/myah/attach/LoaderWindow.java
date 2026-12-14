package dev.myah.attach;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Desktop switcher; discovery, signature checks and injection stay off Swing's event thread. */
final class LoaderWindow extends JFrame {
    private static final Color BACKGROUND = new Color(18, 18, 21), SURFACE = new Color(28, 28, 33);
    private static final Color TEXT = new Color(239, 237, 241), MUTED = new Color(165, 162, 173);
    private static final Color LINE = new Color(47, 46, 54), ACCENT = new Color(234, 179, 201);
    private static final Color SUCCESS = new Color(159, 204, 174), ERROR = new Color(239, 159, 166);
    private static final boolean REDUCED_MOTION = Boolean.getBoolean("myah.reduceMotion");
    private final MotionPanel clients = new MotionPanel();
    private final JLabel status = label("Finding open clients...", 12, MUTED);
    private final JLabel count = label("", 12, MUTED);
    private final SoftButton refresh = new SoftButton("Refresh"), install = new SoftButton("Install");
    private final SoftButton close = new SoftButton("", 1), minimize = new SoftButton("", 2);
    private final List<JButton> actions = new ArrayList<JButton>();
    private final List<SoftButton> animated = new ArrayList<SoftButton>();
    private final Timer refreshTimer, animation;
    private final StateIcon indicator = new StateIcon();
    private boolean working, scanning, finished;
    private String lastTargets;
    private long frameTime;

    static void open() {
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("Panel.background", SURFACE);
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("Button.background", LINE);
        UIManager.put("Button.foreground", TEXT);
        new LoaderWindow().setVisible(true);
    }

    private LoaderWindow() {
        super("Myah");
        setUndecorated(true);
        setResizable(false);
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setSize(496, 570);
        setLocationRelativeTo(null);
        JPanel shell = panel(new BorderLayout());
        shell.setOpaque(true);
        shell.setBackground(BACKGROUND);
        shell.setBorder(BorderFactory.createLineBorder(LINE));
        setContentPane(shell);
        JPanel chrome = panel(new BorderLayout());
        chrome.setBorder(new EmptyBorder(6, 16, 0, 8));
        chrome.add(label("Myah", 11, MUTED), BorderLayout.WEST);
        JPanel controls = panel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
        minimize.setPreferredSize(new Dimension(30, 28));
        close.setPreferredSize(new Dimension(30, 28));
        minimize.getAccessibleContext().setAccessibleName("Minimize");
        close.getAccessibleContext().setAccessibleName("Close Myah");
        controls.add(minimize);
        controls.add(close);
        chrome.add(controls, BorderLayout.EAST);
        MouseAdapter drag = new MouseAdapter() {
            private Point origin;
            @Override public void mousePressed(MouseEvent event) { origin = event.getPoint(); }
            @Override public void mouseDragged(MouseEvent event) {
                Point point = event.getLocationOnScreen();
                setLocation(point.x - origin.x, point.y - origin.y);
            }
        };
        chrome.addMouseListener(drag);
        chrome.addMouseMotionListener(drag);
        shell.add(chrome, BorderLayout.NORTH);
        MotionPanel body = new MotionPanel();
        body.setLayout(new BorderLayout(0, 22));
        body.setBorder(new EmptyBorder(22, 28, 22, 28));
        shell.add(body, BorderLayout.CENTER);

        JPanel top = panel(new BorderLayout(0, 8));
        JPanel brand = panel(new BorderLayout(14, 0));
        try {
            Image image = ImageIO.read(LoaderWindow.class.getResource("/assets/myah/textures/gui/brand.png"));
            setIconImage(image);
            brand.add(new Logo(image), BorderLayout.WEST);
        } catch (Exception unavailable) { /* The product name remains visible without the image. */ }
        JPanel titles = panel(new BorderLayout());
        titles.add(label("Myah", 25, TEXT, Font.BOLD), BorderLayout.NORTH);
        titles.add(label("Client loader", 12, MUTED), BorderLayout.SOUTH);
        brand.add(titles, BorderLayout.CENTER);
        top.add(brand, BorderLayout.NORTH);
        JPanel heading = panel(new BorderLayout(8, 6));
        heading.add(label("Choose a client", 20, TEXT, Font.BOLD), BorderLayout.WEST);
        refresh.setPreferredSize(new Dimension(82, 32));
        heading.add(refresh, BorderLayout.EAST);
        heading.add(count, BorderLayout.SOUTH);
        top.add(heading, BorderLayout.SOUTH);
        body.add(top, BorderLayout.NORTH);

        clients.setLayout(new BoxLayout(clients, BoxLayout.Y_AXIS));
        showEmpty("Finding your clients", "Checking for open Minecraft games...", true);
        JScrollPane scroll = new JScrollPane(clients);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(5, 0));
        scroll.getVerticalScrollBar().setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
            @Override protected void configureScrollBarColors() { thumbColor = new Color(77, 71, 83); trackColor = BACKGROUND; }
            @Override protected JButton createDecreaseButton(int orientation) { return hiddenButton(); }
            @Override protected JButton createIncreaseButton(int orientation) { return hiddenButton(); }
            private JButton hiddenButton() { JButton button = new JButton(); button.setPreferredSize(new Dimension()); return button; }
        });
        body.add(scroll, BorderLayout.CENTER);

        JPanel footer = panel(new BorderLayout(0, 9));
        JPanel autoLoad = panel(new BorderLayout(16, 0));
        autoLoad.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, LINE), new EmptyBorder(18, 0, 0, 0)));
        JPanel installCopy = panel(new GridLayout(2, 1, 0, 5));
        installCopy.add(label("Auto-load on Lunar", 13, TEXT, Font.BOLD));
        installCopy.add(label("Start with your 1.8.9 profile.", 12, MUTED));
        autoLoad.add(installCopy, BorderLayout.CENTER);
        install.setPreferredSize(new Dimension(82, 38));
        autoLoad.add(install, BorderLayout.EAST);
        footer.add(autoLoad, BorderLayout.NORTH);
        JPanel feedback = panel(new BorderLayout(9, 0));
        feedback.setPreferredSize(new Dimension(0, 34));
        indicator.setPreferredSize(new Dimension(14, 30));
        feedback.add(indicator, BorderLayout.WEST);
        feedback.add(status, BorderLayout.CENTER);
        footer.add(feedback, BorderLayout.SOUTH);
        body.add(footer, BorderLayout.SOUTH);

        animated.add(refresh); animated.add(install); animated.add(minimize); animated.add(close);
        refresh.addActionListener(event -> refresh());
        install.addActionListener(event -> install());
        close.addActionListener(event -> requestClose());
        minimize.addActionListener(event -> setState(Frame.ICONIFIED));
        refreshTimer = new Timer(5000, event -> refresh());
        // One clock drives every transition; it sleeps when the interface is still.
        animation = new Timer(16, event -> {
            long now = System.nanoTime();
            float step = Math.min(1, (now - frameTime) / 120000000f);
            frameTime = now;
            boolean moving = body.advance() | clients.advance();
            for (SoftButton button : animated) moving |= button.advance(step);
            if (working || scanning) { indicator.repaint(); moving |= !REDUCED_MOTION; }
            if (!moving) ((Timer) event.getSource()).stop();
        });
        addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent event) {
                body.enter(320);
                animate();
                refreshTimer.start();
                refresh();
            }
            @Override public void windowClosing(WindowEvent event) { requestClose(); }
            @Override public void windowClosed(WindowEvent event) { refreshTimer.stop(); animation.stop(); }
        });
    }

    private static JPanel panel(LayoutManager layout) {
        JPanel panel = new JPanel(layout); panel.setOpaque(false); return panel;
    }

    private static JLabel label(String text, int size, Color color) { return label(text, size, color, Font.PLAIN); }
    private static JLabel label(String text, int size, Color color, int style) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Segoe UI", style, size)); label.setForeground(color); return label;
    }

    private void requestClose() {
        if (working) { setStatus("Wait for the current operation to finish.", MUTED); return; }
        dispose();
    }

    private void animate() { if (!animation.isRunning()) { frameTime = System.nanoTime(); animation.start(); } }

    private void setStatus(String text, Color color) {
        status.setText("<html>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</html>");
        status.setForeground(color);
        indicator.color = color;
        indicator.repaint();
    }

    private void busy(boolean value) {
        working = value;
        refresh.setEnabled(!value && !scanning);
        install.setEnabled(!value); close.setEnabled(!value);
        for (JButton action : actions) action.setEnabled(!value);
        animate();
    }

    private void showEmpty(String title, String description, boolean searching) {
        clients.removeAll();
        clients.add(new EmptyState(title, description, searching));
    }

    void showTargets(List<MyahLauncher.Target> targets) {
        clients.removeAll();
        animated.removeAll(actions);
        actions.clear();
        count.setText(targets.isEmpty() ? "Supported clients appear here automatically." : targets.size() + (targets.size() == 1 ? " client open" : " clients open"));
        if (targets.isEmpty()) showEmpty("No clients open", "Start Minecraft 1.8.9 to get connected.", false);
        for (MyahLauncher.Target target : targets) {
            ClientButton button = new ClientButton(target);
            button.setAlignmentX(Component.LEFT_ALIGNMENT);
            button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 82));
            button.setPreferredSize(new Dimension(430, 82));
            button.addActionListener(event -> load(target));
            clients.add(button); clients.add(Box.createVerticalStrut(10));
            actions.add(button); animated.add(button);
        }
        clients.add(Box.createVerticalGlue());
        clients.revalidate(); clients.repaint();
        clients.enter(220); animate();
        if (!finished) setStatus(targets.isEmpty() ? "Ready when you are." : "Select a client to load Myah.", MUTED);
    }

    private void refresh() {
        if (working || scanning) return;
        scanning = true;
        refresh.setEnabled(false);
        animate();
        new SwingWorker<List<MyahLauncher.Target>, Void>() {
            @Override protected List<MyahLauncher.Target> doInBackground() throws Exception { return MyahLauncher.discover(); }
            @Override protected void done() {
                try {
                    if (!isDisplayable() || working) return;
                    List<MyahLauncher.Target> targets = get();
                    targets.sort(java.util.Comparator.comparingLong(target -> Long.parseLong(target.id)));
                    StringBuilder signature = new StringBuilder();
                    for (MyahLauncher.Target target : targets) signature.append(target.id).append(':').append(target.client).append(':').append(target.version).append(';');
                    if (signature.toString().equals(lastTargets)) return;
                    lastTargets = signature.toString();
                    finished = false;
                    showTargets(targets);
                } catch (Exception failure) {
                    finished = true;
                    setStatus("Couldn't check clients. Try Refresh.", ERROR);
                    if (lastTargets == null) showEmpty("Couldn't find your clients", "Use Refresh to try again.", false);
                } finally { scanning = false; refresh.setEnabled(!working); indicator.repaint(); }
            }
        }.execute();
    }

    private void load(MyahLauncher.Target target) {
        if (!"1.8.9".equals(target.version)) {
            JOptionPane.showMessageDialog(this, "Only Minecraft 1.8.9 is supported.\nThis process reports version: " + target.version, "Myah", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        finished = false;
        busy(true);
        setStatus("Loading Myah into PID " + target.id + "...", MUTED);
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                MyahLauncher.Options options = new MyahLauncher.Options();
                options.client = target.client;
                options.pid = target.id;
                options.waitSeconds = 120;
                options.runtime = "lunar".equals(target.client);
                MyahLauncher.run(options);
                return null;
            }
            @Override protected void done() {
                try { get(); finished = true; setStatus("Myah is loaded. Open it in-game with I.", SUCCESS); }
                catch (Exception failure) {
                    finished = true; setStatus("Couldn't load Myah. Restart the client and retry.", ERROR);
                    JOptionPane.showMessageDialog(LoaderWindow.this,
                        "Myah could not load into PID " + target.id + ".\nIf Myah is already loaded, restart Minecraft first.\nSee the client's [MYAH ATTACH] log for details.",
                        "Myah", JOptionPane.ERROR_MESSAGE);
                } finally { busy(false); }
            }
        }.execute();
    }

    private void install() {
        int choice = JOptionPane.showConfirmDialog(this,
            "Install Myah to load automatically on Lunar 1.8.9?\n\nThe Lunar launcher will restart briefly in the background.\nRunning Minecraft games stay open. Existing JVM flags are kept.\nYour profile settings are backed up before changing them.",
            "Install Myah", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;
        finished = false;
        busy(true);
        setStatus("Installing Myah for Lunar...", MUTED);
        new SwingWorker<Path, Void>() {
            @Override protected Path doInBackground() throws Exception {
                Path app = new java.io.File(MyahLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toPath().getParent();
                String local = System.getenv("LOCALAPPDATA");
                if (local == null) throw new IllegalArgumentException("Windows local app data is unavailable.");
                return LunarStartupInstall.install(LauncherIntegrity.imageRoot(app), Paths.get(local, "Myah", "loader"),
                    Paths.get(System.getProperty("user.home"), ".lunarclient"));
            }
            @Override protected void done() {
                try { get(); finished = true; setStatus("Installed. Launch Lunar 1.8.9 to load Myah.", SUCCESS); }
                catch (Exception failure) {
                    Throwable cause = failure.getCause();
                    String message = cause instanceof IllegalArgumentException ? cause.getMessage()
                        : "Installation could not be verified.\nProfile settings backups are in %LOCALAPPDATA%\\Myah\\loader.";
                    finished = true; setStatus("Installation didn't finish. You can try again.", ERROR);
                    JOptionPane.showMessageDialog(LoaderWindow.this, message, "Myah", JOptionPane.ERROR_MESSAGE);
                } finally { busy(false); }
            }
        }.execute();
    }

    private static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    private class SoftButton extends JButton {
        float hover;
        private final int glyph;
        SoftButton(String text) { this(text, 0); }
        SoftButton(String text, int glyph) {
            super(text); this.glyph = glyph;
            setForeground(TEXT); setFont(new Font("Segoe UI", Font.PLAIN, 12));
            setBorder(new EmptyBorder(8, 12, 8, 12));
            setContentAreaFilled(false); setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter mouse = new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent event) { animate(); }
                @Override public void mouseExited(MouseEvent event) { animate(); }
                @Override public void mousePressed(MouseEvent event) { animate(); }
                @Override public void mouseReleased(MouseEvent event) { animate(); }
            };
            addMouseListener(mouse);
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent event) { animate(); }
                @Override public void focusLost(FocusEvent event) { animate(); }
            });
        }
        boolean advance(float step) {
            float target = isEnabled() && (getModel().isRollover() || isFocusOwner()) ? 1 : 0;
            if (Math.abs(target - hover) < 0.008f) { if (hover != target) { hover = target; repaint(); } return false; }
            hover = REDUCED_MOTION ? target : hover + (target - hover) * step;
            repaint(); return true;
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create(); quality(g);
            int lift = (int) (hover * 9);
            Color base = getModel().isPressed() ? BACKGROUND : SURFACE;
            g.setColor(new Color(base.getRed() + lift, base.getGreen() + lift, base.getBlue() + lift));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            g.setColor(isFocusOwner() ? ACCENT : LINE);
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            g.dispose();
            if (glyph == 0) { super.paintComponent(graphics); return; }
            g = (Graphics2D) graphics.create(); quality(g);
            g.setColor(isEnabled() ? MUTED : LINE);
            int x = getWidth() / 2, y = getHeight() / 2;
            if (glyph == 1) { g.drawLine(x - 4, y - 4, x + 4, y + 4); g.drawLine(x + 4, y - 4, x - 4, y + 4); }
            else g.drawLine(x - 4, y, x + 4, y);
            g.dispose();
        }
    }

    private final class ClientButton extends SoftButton {
        private final MyahLauncher.Target target;
        ClientButton(MyahLauncher.Target target) {
            super(""); this.target = target;
            getAccessibleContext().setAccessibleName("Load Myah into " + target.label() + ", Minecraft " + target.version + ", PID " + target.id);
            getAccessibleContext().setAccessibleDescription("1.8.9".equals(target.version) ? "Load Myah into this client" : "This version is not supported");
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create(); quality(g);
            g.setColor(new Color(42, 38, 45)); g.fillRoundRect(15, 20, 40, 40, 12, 12);
            g.setColor(ACCENT); g.setFont(new Font("Segoe UI", Font.BOLD, 16));
            String initial = target.label().substring(0, 1);
            g.drawString(initial, 35 - g.getFontMetrics().stringWidth(initial) / 2, 46);
            g.setFont(new Font("Segoe UI", Font.BOLD, 14)); g.setColor(isEnabled() ? TEXT : MUTED);
            String name = "forge".equals(target.client) ? "Forge" : "oneclient".equals(target.client) ? "OneClient" : target.label();
            g.drawString(name, 69, 33);
            g.setFont(new Font("Segoe UI", Font.PLAIN, 12)); g.setColor(MUTED);
            String version = "unknown".equals(target.version) ? "Version unknown" : "Minecraft " + target.version;
            g.drawString(version + "   /   PID " + target.id, 69, 55);
            boolean supported = "1.8.9".equals(target.version);
            g.setColor(supported ? ACCENT : MUTED);
            int x = getWidth() - 22, y = 40;
            if (supported) { g.drawLine(x - 4, y - 4, x, y); g.drawLine(x, y, x - 4, y + 4); }
            else { g.drawOval(x - 9, y - 5, 10, 10); g.drawLine(x - 7, y + 3, x - 1, y - 3); }
            g.dispose();
        }
    }

    private static final class Logo extends JComponent {
        private final Image image;
        Logo(Image image) { this.image = image; setPreferredSize(new Dimension(54, 54)); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create(); quality(g);
            g.setClip(new RoundRectangle2D.Float(0, 0, 54, 54, 16, 16));
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(image, 0, 0, 54, 54, null); g.dispose();
        }
    }

    private static final class EmptyState extends JComponent {
        private final String title, description;
        private final boolean searching;
        EmptyState(String title, String description, boolean searching) {
            this.title = title; this.description = description; this.searching = searching;
            setPreferredSize(new Dimension(430, 176));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 200));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            getAccessibleContext().setAccessibleName(title);
            getAccessibleContext().setAccessibleDescription(description);
        }
        @Override public javax.accessibility.AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) accessibleContext = new AccessibleJComponent() { };
            return accessibleContext;
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create(); quality(g);
            int center = getWidth() / 2, y = Math.max(12, (getHeight() - 126) / 2);
            g.setColor(SURFACE); g.fillRoundRect(center - 25, y, 50, 50, 18, 18);
            g.setColor(MUTED); g.drawRoundRect(center - 12, y + 13, 24, 18, 4, 4);
            g.drawLine(center, y + 31, center, y + 36); g.drawLine(center - 6, y + 36, center + 6, y + 36);
            g.setColor(TEXT); g.setFont(new Font("Segoe UI", Font.BOLD, 15));
            g.drawString(title, center - g.getFontMetrics().stringWidth(title) / 2, y + 80);
            g.setColor(MUTED); g.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            g.drawString(description, center - g.getFontMetrics().stringWidth(description) / 2, y + 102);
            if (!searching) { g.setFont(new Font("Segoe UI", Font.PLAIN, 11)); g.setColor(new Color(132, 128, 141));
                String supported = "Forge  /  Lunar  /  Badlion  /  OneClient";
                g.drawString(supported, center - g.getFontMetrics().stringWidth(supported) / 2, y + 126); }
            g.dispose();
        }
    }

    private final class StateIcon extends JComponent {
        private Color color = MUTED;
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create(); quality(g); g.setColor(color);
            if (working || scanning) {
                int angle = REDUCED_MOTION ? 0 : (int) ((System.nanoTime() / 1000000L) % 1000L * 360 / 1000);
                g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawArc(2, getHeight() / 2 - 5, 9, 9, -angle, 240);
            } else g.fillOval(4, getHeight() / 2 - 3, 6, 6);
            g.dispose();
        }
    }

    private static final class MotionPanel extends JPanel {
        private long started;
        private int duration;
        private float progress = 1;
        MotionPanel() { setOpaque(false); }
        void enter(int milliseconds) { duration = milliseconds; started = System.nanoTime(); progress = REDUCED_MOTION ? 1 : 0; repaint(); }
        boolean advance() {
            if (progress >= 1) return false;
            progress = Math.min(1, (System.nanoTime() - started) / (duration * 1000000f));
            repaint(); return progress < 1;
        }
        @Override public void paint(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            float eased = 1 - (float) Math.pow(1 - progress, 3);
            float inherited = g.getComposite() instanceof AlphaComposite ? ((AlphaComposite) g.getComposite()).getAlpha() : 1;
            g.setComposite(AlphaComposite.SrcOver.derive(inherited * eased));
            g.translate(0, Math.round((1 - eased) * 8));
            super.paint(g); g.dispose();
        }
    }
}
