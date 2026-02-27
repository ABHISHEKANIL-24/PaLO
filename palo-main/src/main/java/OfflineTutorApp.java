import ai.djl.Model;
import java.awt.Frame;
import javax.swing.JDialog;
import ai.djl.inference.Predictor;
import ai.djl.ndarray.NDList;
import ai.djl.ndarray.NDManager;
import ai.djl.translate.Translator;
import ai.djl.translate.TranslatorContext;
import net.sourceforge.tess4j.Tesseract;
import javax.swing.table.DefaultTableModel;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.RenderingHints;
import java.awt.GradientPaint;
import java.awt.BasicStroke;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.FileWriter;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.Arrays;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class OfflineTutorApp extends JFrame {

    // --- GUI Components ---
    private JComboBox<String> subjectDropdown;
    private JTextArea questionArea;
    private JLabel aiStatusLabel;
    private JLabel difficultyLabel;
    private QuizOptionButton btnA, btnB, btnC, btnD;
    private JLabel imageViewer;
    private Clip zenClip;
    private VoiceAssistant tts;
    private boolean isSpeechEnabled = true;
    public void setSpeechEnabled(boolean enabled) { this.isSpeechEnabled = enabled; }
    public boolean isSpeechEnabled() { return isSpeechEnabled; }
    public VoiceAssistant getTTS() { return tts; }

    private JTextArea chatArea;
    private JTextField chatInput;
    private JButton sendButton;

    // --- Integrated UI Components ---
    private JPanel mainCardPanel;
    private CardLayout cardLayout;
    private JPanel quizPanel;
    private JPanel chatPanel;
    private JPanel audioPanel;
    private JPanel focusPanel;

    // --- Logic & Data ---
    private Predictor<float[], Float> predictor;
    private List<Float> studentHistory = new ArrayList<>();
    private List<QuizItem> reviewFlashcards = new ArrayList<>();
    public List<QuizItem> getReviewFlashcards() { return reviewFlashcards; }

    private String currentLevel = "EASY";
    private List<QuizItem> easyQuestions = new ArrayList<>();
    private List<QuizItem> easyMediumQuestions = new ArrayList<>();
    private List<QuizItem> mediumQuestions = new ArrayList<>();
    private List<QuizItem> mediumHardQuestions = new ArrayList<>();
    private List<QuizItem> hardQuestions = new ArrayList<>();
    private List<QuizItem> expertQuestions = new ArrayList<>();
    private Set<String> askedQuestionIDs = new HashSet<>();
    private List<QuizItem> sessionLog = new ArrayList<>();
    private QuizItem currentQuestion;

    private int questionCounter = 0;
    private javax.swing.Timer quizTimer;
    private int secondsRemaining;
    private int userSelectedTime = 0;
    private JLabel timerLabel;
    private CircleMasteryPanel circleMastery;
    private CircularTimer clockTimer;
    private JSpinner questionCountSpinner;
    private boolean isAudioMode = false;
    private boolean isChatMode = false;
    private LlamaConnection llamaConnection;
    private JPanel chatBox;
    private JPanel recentChatsPanel;
    private Color currentAccentColor = new Color(0, 220, 255);

    private List<String> currentBannedTopics = new ArrayList<>();
    private String selectedSubject = "General";
    private static final Map<String, List<String>> SUBJECT_BAN_LISTS = new HashMap<>();
    static {
        SUBJECT_BAN_LISTS.put("Physics", Arrays.asList("figure", "table", "shown", "medium", "media", "value", "values", "constant", "constants", "diagram", "consider", "angle", "angles", "solution", "example", "direction", "magnitude", "ray", "rays", "index", "indices"));
        SUBJECT_BAN_LISTS.put("Computer Science", Arrays.asList("figure", "output", "input", "code", "program", "example", "shown", "value", "values", "variable", "variables", "line", "following", "statement"));
        SUBJECT_BAN_LISTS.put("Biology", Arrays.asList("figure", "diagram", "shown", "structure", "structures", "function", "process", "example", "type", "types", "part", "parts"));
        SUBJECT_BAN_LISTS.put("General", Arrays.asList("figure", "table", "shown", "example", "problem", "solution", "chapter"));
    }
    // --- THEME HELPER ---
    public boolean isDarkMode() {
        if (UIManager.getLookAndFeel() == null) return true;
        return UIManager.getLookAndFeel().getClass().getName().contains("Dark");
    }

    public OfflineTutorApp() {
        tts = new VoiceAssistant();
        SplashScreen splash = new SplashScreen();
        splash.setVisible(true);

        new Thread(() -> {
            try {
                initAI();
                loadProgress();
                llamaConnection = new LlamaConnection();
                Thread.sleep(2500);

                SwingUtilities.invokeLater(() -> {
                    splash.dispose();
                    initializeIntegratedUI();
                    setAppIcon();
                    setSize(1400, 850);
                    this.setLocationRelativeTo(null);
                    this.setVisible(false);
                    new PaLOHomePage(this).setVisible(true);
                });
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    // Lightweight wrapper around JButton to keep option-specific styling and feedback
    private class QuizOptionButton extends JButton {
        private final Color themeColor;
        private boolean isBlinking = false;
        private Color currentFeedbackColor = null;

        public QuizOptionButton(String text, Color themeColor) {
            super(text);
            this.themeColor = themeColor;
            setForeground(Color.WHITE);
            setPreferredSize(new Dimension(0, 110));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(new Cursor(Cursor.HAND_CURSOR));
            updateTextAndFont(text);
            addActionListener(e -> checkAnswer(this));
        }

        private void updateTextAndFont(String text) {
            int fontSize = 22;
            if (text.length() > 80) fontSize = 14;
            else if (text.length() > 40) fontSize = 17;

            String htmlText = "<html><body style='width: 250px; text-align: center; " +
                    "font-family: Segoe UI Semibold; font-size: " + fontSize + "pt;'>" +
                    text + "</body></html>";
            super.setText(htmlText);
        }

        @Override
        public void setText(String text) { updateTextAndFont(text); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            if (currentFeedbackColor != null) {
                g2.setColor(isBlinking ? new Color(30, 30, 30, 180) : currentFeedbackColor);
            } else if (getModel().isRollover()) {
                g2.setColor(new Color(themeColor.getRed(), themeColor.getGreen(), themeColor.getBlue(), 120));
            } else {
                g2.setColor(new Color(30, 30, 30, 150));
            }

            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(1.5f));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 20, 20);

            super.paintComponent(g);
            g2.dispose();
        }

        public void setCorrectGlow() {
            this.currentFeedbackColor = new Color(46, 204, 113, 200);
            this.isBlinking = false;
            repaint();
        }

        public void startErrorBlink() {
            this.currentFeedbackColor = new Color(231, 76, 60, 200);
            javax.swing.Timer blinkTimer = new javax.swing.Timer(200, null);

            blinkTimer.addActionListener(e -> {
                isBlinking = !isBlinking;
                repaint();
            });
            blinkTimer.start();

            new javax.swing.Timer(1200, e -> {
                blinkTimer.stop();
                isBlinking = false;
                repaint();
            }).start();
        }

        public void resetVisual() {
            this.currentFeedbackColor = null;
            this.isBlinking = false;
            setOpaque(false);
            repaint();
        }
    }

    class CircleMasteryPanel extends JPanel {
        private int progress = 0;

        public void setProgress(int p) {
            this.progress = p;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            boolean isDark = false;
            if (UIManager.getLookAndFeel() != null) {
                isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
            }

            int w = getWidth();
            int h = getHeight();

            int availableHeight = h - 40;
            int diameter = Math.min(w, availableHeight) - 20;

            if (diameter < 0) diameter = 0;

            int x = (w - diameter) / 2;
            int y = (availableHeight - diameter) / 2 + 5;

            g2.setStroke(new BasicStroke(12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(isDark ? new Color(50, 50, 50) : new Color(220, 220, 220));
            g2.drawArc(x, y, diameter, diameter, 225, -270);

            g2.setColor(new Color(0, 180, 100));
            int arcAngle = (int) ((progress / 100.0) * 270);
            g2.drawArc(x, y, diameter, diameter, 225, -arcAngle);

            g2.setColor(isDark ? Color.WHITE : Color.BLACK);
            g2.setFont(new Font("Segoe UI", Font.BOLD, 36));
            FontMetrics fm = g2.getFontMetrics();
            String bigText = (progress > 0 ? "1" : "0") + "/1";
            int textX = x + (diameter - fm.stringWidth(bigText)) / 2;
            int textY = y + (diameter / 2) + 10;
            g2.drawString(bigText, textX, textY);

            g2.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            g2.setColor(isDark ? new Color(200, 200, 200) : new Color(80, 80, 80));
            String subText = "Solved";
            fm = g2.getFontMetrics();
            g2.drawString(subText, x + (diameter - fm.stringWidth(subText)) / 2, textY + 30);

            g2.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            g2.setColor(isDark ? Color.GRAY : new Color(100, 100, 100));
            String bottomText = "0 Attempting";
            fm = g2.getFontMetrics();
            g2.drawString(bottomText, x + (diameter - fm.stringWidth(bottomText)) / 2, y + diameter + 30);
        }
    }
    private static class QuizItem {
        String id;
        String questionText;
        String displaySentence;
        String correctAnswer;
        String userProvidedAnswer = "";
        List<String> options;
        String originalContext;

        public QuizItem(String q, String display, String a, List<String> opts, String context) {
            this.id = q.hashCode() + "" + a.hashCode();
            this.questionText = q;
            this.displaySentence = display;
            this.correctAnswer = a;
            this.options = opts;
            this.originalContext = context;
        }
    }

    private class BackgroundPanel extends JPanel {
        private ImageIcon gifIcon;
        public BackgroundPanel(String path) {
            File f = new File(path);
            if (f.exists()) this.gifIcon = new ImageIcon(path);
            setOpaque(false);
        }
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            if (gifIcon != null) g2.drawImage(gifIcon.getImage(), 0, 0, getWidth(), getHeight(), this);
            g2.setColor(new Color(0, 0, 0, 110));
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.dispose();
        }
    }

    class CircularTimer extends JComponent {
        private int seconds = 0;
        private final int MAX_SECONDS = 3600;
        private final int INCREMENT = 300;
        private boolean isRunning = false;

        public CircularTimer() {
            setPreferredSize(new Dimension(220, 220));
            setMaximumSize(new Dimension(220, 220));
            setCursor(new Cursor(Cursor.HAND_CURSOR));

            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (e.getPoint().distance(getWidth()/2.0, getHeight()/2.0) < 45) showCustomInputDialog();
                }
                @Override
                public void mouseDragged(MouseEvent e) {
                    if (isRunning) return;
                    double dx = e.getX() - getWidth() / 2.0;
                    double dy = e.getY() - getHeight() / 2.0;
                    double angle = Math.atan2(dy, dx);
                    double normalized = (angle + Math.PI / 2.0) / (2.0 * Math.PI);
                    if (normalized < 0) normalized += 1.0;
                    int rawSeconds = (int) (normalized * MAX_SECONDS);
                    seconds = (rawSeconds / INCREMENT) * INCREMENT;
                    if (seconds == 0 && normalized > 0.1) seconds = MAX_SECONDS;
                    userSelectedTime = seconds;
                    repaint();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        private void showCustomInputDialog() {
            String input = JOptionPane.showInputDialog(this, "Enter minutes (1-60):", "Custom Timer", JOptionPane.PLAIN_MESSAGE);
            try {
                int mins = Integer.parseInt(input);
                if (mins > 0 && mins <= 60) {
                    seconds = mins * 60;
                    userSelectedTime = seconds;
                    repaint();
                }
            } catch (Exception ex) { }
        }

        public void setSeconds(int s) { this.seconds = s; repaint(); }
        public int getSeconds() { return this.seconds; }
        public void setRunning(boolean r) { this.isRunning = r; }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int centerX = getWidth() / 2;
            int centerY = getHeight() / 2;
            int radius = Math.min(getWidth(), getHeight()) / 2 - 25;
            Color themeColor = (isRunning && seconds > 0 && seconds <= 60) ? new Color(255, 45, 85) : currentAccentColor;

            for (int i = 0; i < 60; i++) {
                double angle = Math.toRadians(i * 6 - 90);
                int lineStart = (i % 5 == 0) ? radius - 12 : radius - 6;
                g2.setColor(i % 5 == 0 ? new Color(255, 255, 255, 180) : new Color(255, 255, 255, 60));
                g2.setStroke(new BasicStroke(i % 5 == 0 ? 2f : 1f));
                g2.drawLine((int)(centerX + lineStart * Math.cos(angle)), (int)(centerY + lineStart * Math.sin(angle)),
                        (int)(centerX + radius * Math.cos(angle)), (int)(centerY + radius * Math.sin(angle)));
            }

            int extent = (int) (((double) seconds / MAX_SECONDS) * 360);
            g2.setStroke(new BasicStroke(12, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(themeColor.getRed(), themeColor.getGreen(), themeColor.getBlue(), 40));
            g2.drawArc(centerX - radius, centerY - radius, radius * 2, radius * 2, 90, -extent);

            g2.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(themeColor);
            g2.drawArc(centerX - radius, centerY - radius, radius * 2, radius * 2, 90, -extent);

            if (isRunning) {
                double minAngle = Math.toRadians(((double) seconds / MAX_SECONDS * 360) - 90);
                int mHandLen = radius - 20;
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(centerX, centerY, (int)(centerX + mHandLen * Math.cos(minAngle)), (int)(centerY + mHandLen * Math.sin(minAngle)));

                int currentSecOfMin = seconds % 60;
                double secAngle = Math.toRadians((currentSecOfMin * 6) - 90);
                int sHandLen = radius - 10;
                g2.setColor(new Color(255, 45, 85));
                g2.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(centerX, centerY, (int)(centerX + sHandLen * Math.cos(secAngle)), (int)(centerY + sHandLen * Math.sin(secAngle)));
            }

            double angle = Math.toRadians(((double) seconds / MAX_SECONDS * 360) - 90);
            int knobX = (int) (centerX + radius * Math.cos(angle));
            int knobY = (int) (centerY + radius * Math.sin(angle));
            g2.setColor(new Color(themeColor.getRed(), themeColor.getGreen(), themeColor.getBlue(), 80));
            g2.fillOval(knobX - 10, knobY - 10, 20, 20);
            g2.setColor(Color.WHITE);
            g2.fillOval(knobX - 6, knobY - 6, 12, 12);

            int innerR = 48;
            g2.setColor(new Color(30, 30, 30));
            g2.fillOval(centerX - innerR, centerY - innerR, innerR * 2, innerR * 2);
            g2.setColor(new Color(themeColor.getRed(), themeColor.getGreen(), themeColor.getBlue(), 120));
            g2.setStroke(new BasicStroke(2.5f));
            g2.drawOval(centerX - innerR, centerY - innerR, innerR * 2, innerR * 2);

            g2.setFont(new Font("Segoe UI Black", Font.BOLD, 22));
            g2.setColor(Color.WHITE);
            String timeStr = (seconds < 60 && isRunning) ? seconds + "s" : (seconds / 60) + "m";
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(timeStr, centerX - (fm.stringWidth(timeStr) / 2), centerY + (fm.getAscent() / 3));

            g2.dispose();
        }
    }

    private class TeacherQuizConfigDialog extends JDialog {
        private JSpinner easySpin, medSpin, hardSpin;
        private JTextField quizTitleField;

        public TeacherQuizConfigDialog(Frame owner) {
            super(owner, "Quiz Generator (Teacher Mode)", true);
            setSize(450, 500);
            setLocationRelativeTo(owner);
            setResizable(false);

            JPanel panel = new JPanel(new GridLayout(0, 1, 10, 15)) {
                @Override
                protected void paintComponent(Graphics g) {
                    setBackground(isDarkMode() ? new Color(30, 30, 30) : new Color(245, 245, 250));
                    super.paintComponent(g);
                }
            };
            panel.setBorder(BorderFactory.createEmptyBorder(25, 30, 25, 30));

            autoAddLabel(panel, "QUIZ TITLE");
            quizTitleField = new JTextField("Weekly Assessment - " + selectedSubject) {
                @Override
                protected void paintComponent(Graphics g) {
                    setBackground(isDarkMode() ? new Color(45, 45, 45) : Color.WHITE);
                    setForeground(isDarkMode() ? Color.WHITE : Color.BLACK);
                    setCaretColor(isDarkMode() ? Color.WHITE : Color.BLACK);
                    super.paintComponent(g);
                }
            };
            panel.add(quizTitleField);

            autoAddLabel(panel, "NUMBER OF EASY QUESTIONS");
            easySpin = new JSpinner(new SpinnerNumberModel(5, 0, 50, 1));
            panel.add(easySpin);

            autoAddLabel(panel, "NUMBER OF MEDIUM QUESTIONS");
            medSpin = new JSpinner(new SpinnerNumberModel(5, 0, 50, 1));
            panel.add(medSpin);

            autoAddLabel(panel, "NUMBER OF HARD QUESTIONS");
            hardSpin = new JSpinner(new SpinnerNumberModel(2, 0, 50, 1));
            panel.add(hardSpin);

            JButton btnGenerate = new JButton("SCAN & EXPORT PDF");
            btnGenerate.setFont(new Font("Segoe UI", Font.BOLD, 14));
            btnGenerate.setBackground(new Color(46, 204, 113));
            btnGenerate.setForeground(Color.WHITE);
            btnGenerate.addActionListener(e -> {
                dispose();
                startTeacherWorkflow(quizTitleField.getText(),
                        (int)easySpin.getValue(), (int)medSpin.getValue(), (int)hardSpin.getValue());
            });
            panel.add(btnGenerate);
            add(panel);
        }

        private void autoAddLabel(JPanel p, String txt) {
            JLabel l = new JLabel(txt) {
                @Override
                protected void paintComponent(Graphics g) {
                    setForeground(isDarkMode() ? Color.GRAY : Color.DARK_GRAY);
                    super.paintComponent(g);
                }
            };
            l.setFont(new Font("Segoe UI", Font.BOLD, 10));
            p.add(l);
        }
    }

    private class SplashScreen extends JDialog {
        public SplashScreen() {
            setUndecorated(true);
            setSize(800, 480);
            setLocationRelativeTo(null);

            ImageIcon backgroundGif = new ImageIcon("background.gif");
            JLayeredPane layeredPane = new JLayeredPane();
            layeredPane.setPreferredSize(new Dimension(800, 480));

            JPanel contentPane = new JPanel(new GridBagLayout()) {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    if (backgroundGif != null) g.drawImage(backgroundGif.getImage(), 0, 0, getWidth(), getHeight(), this);
                }
            };
            contentPane.setBounds(0, 0, 800, 480);

            JButton quitBtn = new JButton("<html><div style='text-shadow: 1px 1px 2px #000000;'> Quit X</div></html>");
            quitBtn.setFont(new Font("Segoe UI", Font.BOLD, 14));
            quitBtn.setForeground(Color.WHITE);
            quitBtn.setContentAreaFilled(false);
            quitBtn.setBorderPainted(false);
            quitBtn.setFocusPainted(false);
            quitBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            quitBtn.setBounds(700, 10, 80, 30);
            quitBtn.addActionListener(e -> {
                if (JOptionPane.showConfirmDialog(this, "Are you sure you want to exit PaLO?", "Quit Application", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION) System.exit(0);
            });

            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new java.awt.Insets(40, 60, 40, 60);

            JLabel titleLabel = new JLabel("<html><div style='text-shadow: 3px 3px 6px #000000;'>PaLO</div></html>");
            titleLabel.setFont(new Font("Serif", Font.PLAIN, 110));
            titleLabel.setForeground(Color.WHITE);
            gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 1.0; gbc.weighty = 0.5;
            gbc.anchor = GridBagConstraints.NORTHWEST;
            contentPane.add(titleLabel, gbc);

            String fullNameHtml = "<html><div style='text-shadow: 2px 2px 4px #000000;'>" + "Progressive and<br>Audio assisted<br>Learning<br>Orchestrator</div></html>";
            JLabel fullNameLabel = new JLabel(fullNameHtml);
            fullNameLabel.setFont(new Font("Serif", Font.PLAIN, 28));
            fullNameLabel.setForeground(Color.WHITE);
            gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 1.0; gbc.weighty = 0.5;
            gbc.anchor = GridBagConstraints.SOUTHWEST;
            contentPane.add(fullNameLabel, gbc);

            JLabel initLabel = new JLabel("<html><div style='text-shadow: 1px 1px 3px #000000;'>" + "Initializing Orchestrators.....</div></html>");
            initLabel.setFont(new Font("Segoe UI", Font.ITALIC, 14));
            initLabel.setForeground(new Color(230, 230, 230));
            gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 0; gbc.weighty = 0.5;
            gbc.anchor = GridBagConstraints.SOUTHEAST;
            contentPane.add(initLabel, gbc);

            layeredPane.add(contentPane, JLayeredPane.DEFAULT_LAYER);
            layeredPane.add(quitBtn, JLayeredPane.PALETTE_LAYER);
            add(layeredPane, BorderLayout.CENTER);
        }
    }

    private JPanel createAudioPanel() {
        JPanel mainPanel = new JPanel(new BorderLayout(20, 0));
        mainPanel.setBackground(new Color(28, 28, 28));

        JPanel sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setPreferredSize(new Dimension(300, 800));
        sidebar.setBackground(new Color(35, 35, 35));
        sidebar.setBorder(BorderFactory.createEmptyBorder(25, 15, 25, 15));

        JLabel titleLabel = new JLabel("Audio Assisted Mode");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 24));
        titleLabel.setForeground(new Color(52, 152, 219));
        titleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        sidebar.add(titleLabel);
        sidebar.add(Box.createRigidArea(new Dimension(0, 30)));

        JButton btnStartVoice = new JButton("Start Voice Recognition");
        btnStartVoice.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnStartVoice.setMaximumSize(new Dimension(240, 50));
        btnStartVoice.setFont(new Font("Segoe UI Black", Font.BOLD, 14));
        btnStartVoice.setBackground(new Color(52, 152, 219));
        btnStartVoice.setForeground(Color.WHITE);
        btnStartVoice.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnStartVoice.addActionListener(e -> startVoiceRecognition());
        sidebar.add(btnStartVoice);

        JPanel audioContent = new JPanel(new BorderLayout());
        audioContent.setOpaque(false);
        JLabel status = new JLabel("<html><center>🎙<br>Audio Mode Ready</center></html>", SwingConstants.CENTER);
        status.setFont(new Font("Segoe UI", Font.PLAIN, 18));
        status.setForeground(Color.WHITE);
        audioContent.add(status, BorderLayout.CENTER);

        mainPanel.add(sidebar, BorderLayout.WEST);
        mainPanel.add(audioContent, BorderLayout.CENTER);

        return mainPanel;
    }

    public void switchToFocusMode() {
        isChatMode = false;
        isAudioMode = false;
        focusPanel.removeAll();
        focusPanel.add(createFocusPanel(), BorderLayout.CENTER);
        cardLayout.show(mainCardPanel, "FOCUS");
        this.dispose();
        this.setUndecorated(true);
        this.setExtendedState(JFrame.MAXIMIZED_BOTH);
        this.setVisible(true);
        focusPanel.revalidate();
        focusPanel.repaint();
    }

    private void initializeIntegratedUI() {
        initializeComponents();
        cardLayout = new CardLayout();
        mainCardPanel = new JPanel(cardLayout);
        mainCardPanel.setBackground(new Color(28, 28, 28));
        focusPanel = new JPanel(new BorderLayout());
        focusPanel.setBackground(new Color(18, 18, 18));
        mainCardPanel.add(focusPanel, "FOCUS");
        setTitle("PaLO - Adaptive Learning Orchestrator");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                int response = JOptionPane.showConfirmDialog(null, "Exit PaLO entirely?", "Confirm Exit", JOptionPane.YES_NO_OPTION);
                if (response == JOptionPane.YES_OPTION) {
                    saveChatHistory();
                    saveProgress();
                    System.exit(0);
                }
            }
        });

        JPanel blankPlaceholder = new JPanel();
        blankPlaceholder.setBackground(new Color(28, 28, 28));
        mainCardPanel.add(blankPlaceholder, "BLANK");

        quizPanel = createQuizPanel();
        mainCardPanel.add(quizPanel, "QUIZ");
        chatPanel = createChatPanel();
        mainCardPanel.add(chatPanel, "CHAT");
        audioPanel = createAudioPanel();
        mainCardPanel.add(audioPanel, "AUDIO");
        setLayout(new BorderLayout());
        add(mainCardPanel, BorderLayout.CENTER);
        cardLayout.show(mainCardPanel, "BLANK");
        this.setVisible(false);
    }

    public void syncThemeBackgrounds() {
        boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
        Color bg = isDark ? new Color(28, 28, 28) : new Color(245, 245, 250);

        if (mainCardPanel != null) mainCardPanel.setBackground(bg);
        if (quizPanel != null) quizPanel.setBackground(bg);
        if (chatPanel != null) chatPanel.setBackground(bg);
        if (focusPanel != null) focusPanel.setBackground(bg);

        SwingUtilities.updateComponentTreeUI(this);
    }

    private JPanel createFocusPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        boolean isDark = isDarkMode();
        panel.setBackground(isDark ? new Color(18, 18, 18) : new Color(245, 245, 250));

        JLabel title = new JLabel("SELECT OPTIONS", SwingConstants.CENTER);
        title.setFont(new Font("Segoe UI", Font.BOLD, 32));
        title.setForeground(isDarkMode() ? Color.WHITE : Color.BLACK);
        title.setBorder(BorderFactory.createEmptyBorder(100, 0, 40, 0));
        panel.add(title, BorderLayout.NORTH);

        JPanel centerWrapper = new JPanel(new GridBagLayout());
        centerWrapper.setOpaque(false);

        JPanel grid = new JPanel(new GridLayout(2, 2, 25, 25));
        grid.setOpaque(false);
        grid.setPreferredSize(new Dimension(800, 350));

        JButton pomodoro = createTechniqueButton("POMODORO", "25m Work | 5m Rest", new Color(231, 76, 60));
        JButton flowState = createTechniqueButton("FLOW STATE", "90m Deep Work | 15m Rest", new Color(52, 152, 219));
        JButton rule5217 = createTechniqueButton("52 / 17 RULE", "Science-backed Productivity", new Color(46, 204, 113));
        JButton customZen = createTechniqueButton("CUSTOM ZEN", "Set your own intervals", new Color(155, 89, 182));

        pomodoro.addActionListener(e -> startFocusTimerInternal(25, 5));
        flowState.addActionListener(e -> startFocusTimerInternal(90, 15));
        rule5217.addActionListener(e -> startFocusTimerInternal(52, 17));
        customZen.addActionListener(e -> launchCustomFocus());

        grid.add(pomodoro); grid.add(flowState);
        grid.add(rule5217); grid.add(customZen);

        centerWrapper.add(grid);
        panel.add(centerWrapper, BorderLayout.CENTER);

        JButton backBtn = new JButton("BACK TO MENU");
        backBtn.setForeground(isDarkMode() ? Color.LIGHT_GRAY : new Color(80, 80, 80));
        backBtn.setContentAreaFilled(false);
        backBtn.setBorderPainted(false);
        backBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        backBtn.addActionListener(e -> {
            this.dispose();
            this.setUndecorated(false);
            this.setExtendedState(JFrame.NORMAL);
            this.setSize(1400, 850);
            this.setLocationRelativeTo(null);
            SwingUtilities.updateComponentTreeUI(this);
            this.setVisible(true);
            new PaLOHomePage(this).setVisible(true);
        });

        JPanel bottomPanel = new JPanel();
        bottomPanel.setOpaque(false);
        bottomPanel.setBorder(BorderFactory.createEmptyBorder(0, 0, 80, 0));
        bottomPanel.add(backBtn);
        panel.add(bottomPanel, BorderLayout.SOUTH);

        return panel;
    }

    private void launchCustomFocus() {
        String w = JOptionPane.showInputDialog(this, "Work minutes:", "Custom Zen", JOptionPane.PLAIN_MESSAGE);
        String r = JOptionPane.showInputDialog(this, "Rest minutes:", "Custom Zen", JOptionPane.PLAIN_MESSAGE);
        try {
            int wm = Integer.parseInt(w);
            int rm = Integer.parseInt(r);
            startFocusTimerInternal(wm, rm);
        } catch (Exception ex) { }
    }

    private void startFocusTimerInternal(int workMins, int restMins) {
        if (focusPanel == null) return;
        focusPanel.removeAll();

        BackgroundPanel sessionBG = new BackgroundPanel("assets/focus_bg.jpg");
        sessionBG.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();

        JLabel statusLabel = new JLabel("DEEP FOCUS ACTIVE");
        statusLabel.setFont(new Font("Segoe UI Black", Font.BOLD, 32));
        statusLabel.setForeground(currentAccentColor);

        CircularTimer timer = new CircularTimer();
        timer.setSeconds(workMins * 60);
        timer.setRunning(true);

        JButton btnAbort = new JButton("ABORT SESSION");
        btnAbort.setForeground(isDarkMode() ? Color.GRAY : Color.DARK_GRAY);
        btnAbort.setContentAreaFilled(false);
        btnAbort.addActionListener(e -> switchToFocusMode());

        javax.swing.Timer countdown = new javax.swing.Timer(1000, e -> {
            if (timer.getSeconds() > 0) {
                timer.setSeconds(timer.getSeconds() - 1);
            } else {
                ((javax.swing.Timer)e.getSource()).stop();
                playNotificationBell();
                triggerRestModeInternal(restMins);
            }
        });

        gbc.gridy = 0; gbc.insets = new Insets(0, 0, 20, 0);
        sessionBG.add(statusLabel, gbc);
        gbc.gridy = 1;
        sessionBG.add(timer, gbc);
        gbc.gridy = 2;
        sessionBG.add(btnAbort, gbc);

        focusPanel.add(sessionBG, BorderLayout.CENTER);
        focusPanel.revalidate();
        focusPanel.repaint();
        countdown.start();
    }

    private void initializeComponents() {
        circleMastery = new CircleMasteryPanel();
        clockTimer = new CircularTimer();
        String[] subjects = {"Computer Science", "Mathematics", "AI Concepts", "Data Science"};
        subjectDropdown = new JComboBox<>(subjects);
        subjectDropdown.setBackground(new Color(50, 50, 50));
        subjectDropdown.setForeground(Color.WHITE);

        questionCountSpinner = new JSpinner(new SpinnerNumberModel(10, 5, 30, 1));
        JComponent editor = questionCountSpinner.getEditor();
        if (editor instanceof JSpinner.DefaultEditor) {
            JFormattedTextField textField = ((JSpinner.DefaultEditor) editor).getTextField();
            textField.setBackground(new Color(50, 50, 50));
            textField.setForeground(Color.WHITE);
            textField.setCaretColor(Color.WHITE);
            textField.setEditable(true);
        }

        chatInput = new JTextField() {
            @Override
            protected void paintComponent(Graphics g) {
                setBackground(isDarkMode() ? Color.BLACK : Color.WHITE);
                setForeground(isDarkMode() ? Color.WHITE : Color.BLACK);
                setCaretColor(isDarkMode() ? Color.WHITE : Color.BLACK);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isDarkMode() ? Color.BLACK : Color.WHITE);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 25, 25);
                if (hasFocus() || getMousePosition() != null) {
                    float[] fractions = {0.0f, 0.5f, 1.0f};
                    Color[] colors = {new Color(0, 255, 255), new Color(255, 0, 255), new Color(255, 165, 0)};
                    g2.setPaint(new LinearGradientPaint(0, 0, getWidth(), getHeight(), fractions, colors));
                    g2.setStroke(new BasicStroke(2.0f));
                    g2.drawRoundRect(1, 1, getWidth()-2, getHeight()-2, 25, 25);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };

        sendButton = new JButton();

        chatBox = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                setBackground(isDarkMode() ? new Color(28, 28, 28) : new Color(245, 245, 250));
                super.paintComponent(g);
            }
        };

        chatArea = new JTextArea();

        difficultyLabel = new JLabel("Question #1 | Current Level: EASY", SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics g) {
                setForeground(isDarkMode() ? Color.WHITE : Color.BLACK);
                super.paintComponent(g);
            }
        };

        questionArea = new JTextArea() {
            @Override
            protected void paintComponent(Graphics g) {
                setBackground(isDarkMode() ? new Color(28, 28, 28) : new Color(245, 245, 250));
                setForeground(isDarkMode() ? Color.WHITE : Color.BLACK);
                super.paintComponent(g);
            }
        };
        questionArea.setEditable(false);
        questionArea.setLineWrap(true);
        questionArea.setWrapStyleWord(true);

        btnA = createOptionButton("-", new Color(52, 152, 219));
        btnB = createOptionButton("-", new Color(155, 89, 182));
        btnC = createOptionButton("-", new Color(46, 204, 113));
        btnD = createOptionButton("-", new Color(241, 196, 15));
        attachVoice(btnA);
        attachVoice(btnB);
        attachVoice(btnC);
        attachVoice(btnD);

        questionArea.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (currentQuestion != null) {
                    tts.speak(currentQuestion.questionText);
                }
            }
        });
        aiStatusLabel = new JLabel("AI Status: Ready", SwingConstants.CENTER);
        aiStatusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        aiStatusLabel.setForeground(Color.LIGHT_GRAY);
    }

    public void switchToQuizMode() {
        isChatMode = false;
        isAudioMode = false;
        animatePanelTransition("QUIZ");
    }

    public void switchToChatMode() {
        isChatMode = true;
        isAudioMode = false;
        animatePanelTransition("CHAT");
    }

    public void switchToAudioMode() {
        isChatMode = false;
        isAudioMode = true;
        animatePanelTransition("AUDIO");
    }

    private void animatePanelTransition(String targetPanel) {
        cardLayout.show(mainCardPanel, targetPanel);
        revalidate();
        repaint();
    }

    private JPanel createQuizPanel() {
        JPanel mainPanel = new JPanel(new BorderLayout(20, 0));

        JPanel sidebar = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                setBackground(isDarkMode() ? new Color(35, 35, 35) : new Color(230, 230, 235));
                super.paintComponent(g);
            }
        };
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setPreferredSize(new Dimension(300, 850));
        sidebar.setBorder(BorderFactory.createEmptyBorder(25, 20, 25, 20));

        addSidebarSection(sidebar, "OVERALL MASTERY", circleMastery);
        sidebar.add(Box.createRigidArea(new Dimension(0, 30)));

        addSidebarSection(sidebar, "QUIZ DURATION", clockTimer);
        sidebar.add(Box.createRigidArea(new Dimension(0, 5)));
        timerLabel = new JLabel("Timer: Off", SwingConstants.CENTER);
        timerLabel.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        timerLabel.setForeground(Color.LIGHT_GRAY);
        timerLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        sidebar.add(timerLabel);
        sidebar.add(Box.createRigidArea(new Dimension(0, 25)));

        JLabel countLabel = new JLabel("QUESTIONS TO GENERATE");
        countLabel.setFont(new Font("Segoe UI", Font.BOLD, 10));
        countLabel.setForeground(Color.GRAY);
        countLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        sidebar.add(countLabel);
        sidebar.add(Box.createRigidArea(new Dimension(0, 8)));

        questionCountSpinner.setMaximumSize(new Dimension(240, 40));
        questionCountSpinner.setAlignmentX(Component.CENTER_ALIGNMENT);
        sidebar.add(questionCountSpinner);
        sidebar.add(Box.createRigidArea(new Dimension(0, 30)));
        sidebar.add(Box.createRigidArea(new Dimension(0, 20)));

        autoAddSidebarLabel(sidebar, "VOICE SPEED (RATE)");
        JSlider rateSlider = createModernSlider(100, 200, 130);
        rateSlider.addChangeListener(e -> tts.setRate(rateSlider.getValue()));
        rateSlider.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                int percent = (int)((rateSlider.getValue() - 100) / (200.0 - 100.0) * 100);
                tts.speak("Speed set to " + percent + " percent");
            }
        });
        sidebar.add(rateSlider);
        sidebar.add(Box.createRigidArea(new Dimension(0, 15)));

        autoAddSidebarLabel(sidebar, "VOICE PITCH");
        JSlider pitchSlider = createModernSlider(50, 150, 110);
        pitchSlider.addChangeListener(e -> tts.setPitch(pitchSlider.getValue()));
        pitchSlider.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                int percent = (int)((pitchSlider.getValue() - 50) / (150.0 - 50.0) * 100);
                tts.speak("Pitch set to " + percent + " percent");
            }
        });
        sidebar.add(pitchSlider);
        sidebar.add(Box.createRigidArea(new Dimension(0, 10)));

        JButton btnTestVoice = new JButton("TEST VOICE") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isRollover() ? new Color(100, 100, 100) : new Color(60, 60, 60));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
                super.paintComponent(g);
                g2.dispose();
            }
        };
        styleSidebarButton(btnTestVoice);
        attachVoice(btnTestVoice);
        btnTestVoice.addActionListener(e -> {
            tts.speak("Testing voice speed and pitch. Is this comfortable for you?");
        });
        sidebar.add(btnTestVoice);
        sidebar.add(Box.createRigidArea(new Dimension(0, 25)));
        aiStatusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        sidebar.add(aiStatusLabel);
        sidebar.add(Box.createRigidArea(new Dimension(0, 20)));

        JButton btnScan = new JButton("SCAN TEXTBOOK") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(52, 152, 219));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 25, 25);
                super.paintComponent(g);
                g2.dispose();
            }
        };
        styleSidebarButton(btnScan);
        btnScan.addActionListener(e -> performScan());
        attachVoice(btnScan);
        sidebar.add(btnScan);
        sidebar.add(Box.createRigidArea(new Dimension(0, 15)));

        JButton btnEndQuiz = new JButton("END QUIZ") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isRollover() ? new Color(231, 76, 60) : new Color(231, 76, 60, 150));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 25, 25);
                super.paintComponent(g);
                g2.dispose();
            }
        };
        styleSidebarButton(btnEndQuiz);
        btnEndQuiz.addActionListener(e -> {
            if (quizTimer != null) quizTimer.stop();
            if (clockTimer != null) {
                clockTimer.setRunning(false);
                clockTimer.setSeconds(0);
            }
            stopZenMusic();
            if (!sessionLog.isEmpty()) showPerformanceReport();
            saveProgress();
            easyQuestions.clear();
            easyMediumQuestions.clear();
            mediumQuestions.clear();
            mediumHardQuestions.clear();
            hardQuestions.clear();
            expertQuestions.clear();
            askedQuestionIDs.clear();
            sessionLog.clear();
            questionCounter = 0;
            currentQuestion = null;
            currentLevel = "EASY";
            questionArea.setText("");
            difficultyLabel.setText("Question #1 | Current Level: EASY");
            difficultyLabel.setForeground(Color.WHITE);
            resetButtonStyles();
            btnA.setEnabled(false); btnB.setEnabled(false);
            btnC.setEnabled(false); btnD.setEnabled(false);
            btnA.setText("-"); btnB.setText("-"); btnC.setText("-"); btnD.setText("-");
            this.setVisible(false);
            if (cardLayout != null) cardLayout.show(mainCardPanel, "BLANK");
            SwingUtilities.invokeLater(() -> {
                PaLOHomePage home = new PaLOHomePage(this);
                home.setVisible(true);
            });
        });
        sidebar.add(btnEndQuiz);
        attachVoice(btnEndQuiz);
        sidebar.add(Box.createVerticalGlue());

        JPanel quizContent = new JPanel(new BorderLayout(20, 20));
        quizContent.setOpaque(false);
        quizContent.setBorder(BorderFactory.createEmptyBorder(30, 10, 30, 30));

        difficultyLabel.setFont(new Font("Segoe UI Semibold", Font.PLAIN, 18));
        questionArea.setFont(new Font("Segoe UI", Font.PLAIN, 24));
        questionArea.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(60, 60, 60), 1),
                BorderFactory.createEmptyBorder(25, 30, 25, 30)
        ));

        JPanel btnGrid = new JPanel(new GridLayout(2, 2, 25, 25));
        btnGrid.setOpaque(false);
        btnGrid.add(btnA); btnGrid.add(btnB);
        btnGrid.add(btnC); btnGrid.add(btnD);

        quizContent.add(difficultyLabel, BorderLayout.NORTH);
        JScrollPane qScroll = new JScrollPane(questionArea);
        qScroll.getViewport().setOpaque(false);
        qScroll.setOpaque(false);
        qScroll.setBorder(null);
        quizContent.add(qScroll, BorderLayout.CENTER);
        quizContent.add(btnGrid, BorderLayout.SOUTH);

        mainPanel.add(sidebar, BorderLayout.WEST);
        mainPanel.add(quizContent, BorderLayout.CENTER);

        return mainPanel;
    }

    private void styleSidebarButton(JButton btn) {
        btn.setAlignmentX(Component.CENTER_ALIGNMENT);
        btn.setMaximumSize(new Dimension(240, 50));
        btn.setPreferredSize(new Dimension(240, 50));
        btn.setFont(new Font("Segoe UI Semibold", Font.PLAIN, 13));
        btn.setForeground(Color.WHITE);
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
    }

    private JSlider createModernSlider(int min, int max, int value) {
        JSlider slider = new JSlider(min, max, value);
        slider.setOpaque(false);
        slider.setForeground(currentAccentColor);
        slider.setMaximumSize(new Dimension(240, 40));
        slider.setCursor(new Cursor(Cursor.HAND_CURSOR));
        slider.setMajorTickSpacing((max - min) / 2);
        slider.setPaintTicks(false);
        return slider;
    }

    private JPanel createChatPanel() {
        JPanel mainPanel = new JPanel(new BorderLayout(20, 0));

        JPanel sidebar = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                setBackground(isDarkMode() ? new Color(35, 35, 35) : new Color(230, 230, 235));
                super.paintComponent(g);
            }
        };
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setPreferredSize(new Dimension(260, 850));
        sidebar.setBorder(BorderFactory.createEmptyBorder(25, 20, 25, 20));

        JLabel titleLabel = new JLabel("Talk to AI") {
            @Override
            protected void paintComponent(Graphics g) {
                setForeground(isDarkMode() ? Color.WHITE : Color.BLACK);
                super.paintComponent(g);
            }
        };
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 24));
        titleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        sidebar.add(titleLabel);
        sidebar.add(Box.createRigidArea(new Dimension(0, 25)));

        JButton btnNewChat = createSidebarPillButton("NEW CHAT", new Color(60, 60, 60));
        btnNewChat.setMaximumSize(new Dimension(220, 45));
        btnNewChat.addActionListener(e -> startNewChat());
        sidebar.add(btnNewChat);
        sidebar.add(Box.createRigidArea(new Dimension(0, 30)));

        this.recentChatsPanel = new JPanel();
        recentChatsPanel.setLayout(new BoxLayout(recentChatsPanel, BoxLayout.Y_AXIS));
        recentChatsPanel.setOpaque(false);

        JScrollPane recentScroll = new JScrollPane(recentChatsPanel);
        recentScroll.setOpaque(false);
        recentScroll.getViewport().setOpaque(false);
        recentScroll.setBorder(null);
        sidebar.add(recentScroll);
        sidebar.add(Box.createVerticalGlue());

        JButton btnBack = new JButton("EXIT TO DASHBOARD") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isDarkMode() ? Color.WHITE : new Color(50, 50, 50));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
                super.paintComponent(g);
                g2.dispose();
            }
        };
        btnBack.setMaximumSize(new Dimension(220, 50));
        btnBack.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnBack.setForeground(Color.BLACK);
        btnBack.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnBack.setContentAreaFilled(false);
        btnBack.setBorderPainted(false);
        btnBack.setFocusPainted(false);
        btnBack.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnBack.addActionListener(e -> {
            saveChatHistory();
            this.setVisible(false);
            new PaLOHomePage(this).setVisible(true);
        });
        sidebar.add(btnBack);

        JPanel chatContent = new JPanel(new BorderLayout(0, 0));
        chatContent.setOpaque(false);
        chatContent.setBorder(BorderFactory.createEmptyBorder(15, 10, 10, 20));

        chatBox.setLayout(new BoxLayout(chatBox, BoxLayout.Y_AXIS));

        JScrollPane chatScroll = new JScrollPane(chatBox);
        chatScroll.setBorder(null);
        chatScroll.getVerticalScrollBar().setUnitIncrement(16);
        chatScroll.setOpaque(false);
        chatScroll.getViewport().setOpaque(false);

        JPanel inputWrapper = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 10));
        inputWrapper.setOpaque(false);

        chatInput.setOpaque(false);
        chatInput.setPreferredSize(new Dimension(450, 50));
        chatInput.setBorder(BorderFactory.createEmptyBorder(10, 18, 10, 18));
        chatInput.addActionListener(e -> sendChatMessage());

        sendButton = new JButton() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                float[] fractions = {0.0f, 0.5f, 1.0f};
                Color[] colors = {new Color(0, 255, 255), new Color(255, 0, 255), new Color(255, 165, 0)};
                g2.setPaint(new LinearGradientPaint(0, 0, getWidth(), getHeight(), fractions, colors));
                g2.setStroke(new BasicStroke(getModel().isRollover() ? 3.5f : 2.0f));
                g2.drawRoundRect(2, 2, getWidth()-4, getHeight()-4, 20, 20);
                g2.setColor(isDarkMode() ? new Color(40, 40, 40) : Color.WHITE);
                g2.fillRoundRect(4, 4, getWidth()-8, getHeight()-8, 20, 20);
                g2.setColor(isDarkMode() ? Color.WHITE : Color.BLACK);
                int size = 8;
                Path2D.Double arrow = new Path2D.Double();
                arrow.moveTo(getWidth()/2.0 - size/2.0, getHeight()/2.0 - size);
                arrow.lineTo(getWidth()/2.0 + size, getHeight()/2.0);
                arrow.lineTo(getWidth()/2.0 - size/2.0, getHeight()/2.0 + size);
                arrow.closePath();
                g2.fill(arrow);
                g2.dispose();
            }
        };
        sendButton.setPreferredSize(new Dimension(85, 50));
        sendButton.setContentAreaFilled(false);
        sendButton.setBorderPainted(false);
        sendButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        sendButton.addActionListener(e -> sendChatMessage());

        inputWrapper.add(chatInput);
        inputWrapper.add(sendButton);

        chatContent.add(chatScroll, BorderLayout.CENTER);
        chatContent.add(inputWrapper, BorderLayout.SOUTH);

        mainPanel.add(sidebar, BorderLayout.WEST);
        mainPanel.add(chatContent, BorderLayout.CENTER);

        updateRecentChatsUI();
        return mainPanel;
    }

    private class ChatBubble extends JPanel {
        private JTextArea area;
        private float alpha = 0.0f;

        public ChatBubble(String text, boolean isUser) {
            setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(1, 15, 1, 15));

            JLabel avatar = new JLabel(isUser ? "T" : "AI", SwingConstants.CENTER) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(isUser ? new Color(52, 152, 219) : new Color(155, 89, 182));
                    g2.fillOval(0, 0, getWidth(), getHeight());
                    super.paintComponent(g);
                    g2.dispose();
                }
            };
            avatar.setPreferredSize(new Dimension(32, 32));
            avatar.setMaximumSize(new Dimension(32, 32));
            avatar.setForeground(Color.WHITE);
            avatar.setFont(new Font("Segoe UI", Font.BOLD, 10));

            this.area = new JTextArea(text) {
                @Override
                protected void paintComponent(Graphics g) {
                    setForeground(isDarkMode() ? Color.WHITE : Color.BLACK);
                    super.paintComponent(g);
                }
            };
            area.setLineWrap(true);
            area.setWrapStyleWord(true);
            area.setEditable(false);
            area.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            area.setOpaque(false);
            area.setBorder(BorderFactory.createEmptyBorder(8, 15, 8, 15));

            JPanel pill = new JPanel(new BorderLayout()) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
                    g2.setColor(isDarkMode() ? (isUser ? new Color(40, 40, 40) : new Color(30, 30, 30)) : (isUser ? new Color(220, 220, 225) : new Color(230, 230, 235)));
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
                    g2.dispose();
                }
            };
            pill.setOpaque(false);
            pill.add(area, BorderLayout.CENTER);

            int maxW = (int)(OfflineTutorApp.this.getWidth() * 0.50);
            pill.setMaximumSize(new Dimension(maxW, Integer.MAX_VALUE));

            if (isUser) {
                add(Box.createHorizontalGlue());
                add(pill);
                add(Box.createRigidArea(new Dimension(8, 0)));
                add(avatar);
            } else {
                add(avatar);
                add(Box.createRigidArea(new Dimension(8, 0)));
                add(pill);
                add(Box.createHorizontalGlue());
            }

            new javax.swing.Timer(15, e -> {
                alpha += 0.1f;
                if (alpha >= 1.0f) { alpha = 1.0f; ((javax.swing.Timer)e.getSource()).stop(); }
                repaint();
            }).start();
        }
        public JTextArea getTextArea() { return this.area; }
    }

    private JButton createSidebarPillButton(String text, Color accent) {
        JButton btn = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (getModel().isPressed()) g2.setColor(accent.darker());
                else if (getModel().isRollover()) g2.setColor(accent.brighter());
                else g2.setColor(accent);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
                g2.setColor(Color.WHITE);
                g2.setFont(new Font("Segoe UI", Font.BOLD, 12));
                FontMetrics fm = g2.getFontMetrics();
                int x = (getWidth() - fm.stringWidth(getText())) / 2;
                int y = (getHeight() + fm.getAscent()) / 2 - 2;
                g2.drawString(getText(), x, y);
                g2.dispose();
            }
        };
        btn.setAlignmentX(Component.CENTER_ALIGNMENT);
        btn.setMaximumSize(new Dimension(240, 45));
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private void startVoiceRecognition() {
        JOptionPane.showMessageDialog(this, "Voice recognition feature coming soon!", "Audio Mode", JOptionPane.INFORMATION_MESSAGE);
    }

    private void initAI() {
        try {
            Path modelPath = Paths.get("tutor_brain.pt");
            if (!modelPath.toFile().exists()) {
                System.err.println("AI Engine: Model file 'tutor_brain.pt' not found. Running in rule-based mode.");
                return;
            }
            Model model = Model.newInstance("AdaptiveTutor");
            model.load(modelPath);
            this.predictor = model.newPredictor(new TutorTranslator());
            SwingUtilities.invokeLater(() -> {
                if (aiStatusLabel != null) aiStatusLabel.setText("AI Engine: Neural Network Loaded");
            });
        } catch (Exception e) {
            System.err.println("AI Initialization Error: " + e.getMessage());
        }
    }

    private void sendChatMessage() {
        String userMessage = chatInput.getText().trim();
        if (userMessage.isEmpty()) return;

        chatBox.add(new ChatBubble(userMessage, true));
        chatBox.add(Box.createRigidArea(new Dimension(0, 5)));
        chatInput.setText("");

        ChatBubble aiResponseBubble = new ChatBubble("", false);
        chatBox.add(aiResponseBubble);
        chatBox.add(Box.createRigidArea(new Dimension(0, 5)));

        JTextArea aiTextArea = aiResponseBubble.getTextArea();
        aiTextArea.setText("Thinking...");

        chatBox.revalidate();
        chatBox.repaint();
        scrollToBottom();

        chatInput.setEnabled(false);
        sendButton.setEnabled(false);

        new Thread(() -> {
            try {
                llamaConnection.askStreaming(userMessage, new LlamaConnection.StreamHandler() {
                    boolean firstToken = true;
                    @Override
                    public void handleToken(String token) {
                        SwingUtilities.invokeLater(() -> {
                            if (firstToken) {
                                aiTextArea.setText("");
                                firstToken = false;
                            }
                            aiTextArea.append(token);
                            chatBox.revalidate();
                            scrollToBottom();
                        });
                    }
                    @Override
                    public void handleComplete() {
                        SwingUtilities.invokeLater(() -> {
                            finishGeneration();
                            saveChatHistory();
                            updateRecentChatsUI();
                        });
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    aiTextArea.setText("Error: " + ex.getMessage());
                    finishGeneration();
                });
            }
        }).start();
    }

    private void updateRecentChatsUI() {
        recentChatsPanel.removeAll();
        File folder = new File("chats/");
        if (!folder.exists()) folder.mkdir();
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) return;
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));

        for (File f : files) {
            JPanel entryPanel = new JPanel(new BorderLayout(8, 0));
            entryPanel.setOpaque(false);
            entryPanel.setMaximumSize(new Dimension(280, 45));

            String fileName = f.getName().replace(".json", "");
            String displayName = fileName.length() > 18 ? fileName.substring(0, 16) + ".." : fileName;

            JButton snippet = createSidebarPillButton(displayName, new Color(50, 50, 50));
            snippet.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            snippet.addActionListener(e -> loadSpecificChat(f));

            JButton btnDel = new JButton("X") {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(getModel().isRollover() ? new Color(231, 76, 60) : new Color(255, 255, 255, 80));
                    g2.setFont(getFont());
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(getText(), (getWidth()-fm.stringWidth(getText()))/2, (getHeight()+fm.getAscent())/2 - 2);
                    g2.dispose();
                }
            };
            btnDel.setPreferredSize(new Dimension(30, 45));
            btnDel.setContentAreaFilled(false);
            btnDel.setBorderPainted(false);
            btnDel.setFocusPainted(false);
            btnDel.setCursor(new Cursor(Cursor.HAND_CURSOR));

            btnDel.addActionListener(e -> {
                int confirm = JOptionPane.showConfirmDialog(this,
                        "Permanently delete this chat history?", "Confirm Delete",
                        JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (confirm == JOptionPane.YES_OPTION) {
                    if (f.delete()) {
                        updateRecentChatsUI();
                        chatBox.removeAll();
                        chatBox.revalidate();
                        chatBox.repaint();
                    }
                }
            });

            entryPanel.add(snippet, BorderLayout.CENTER);
            entryPanel.add(btnDel, BorderLayout.EAST);
            recentChatsPanel.add(entryPanel);
            recentChatsPanel.add(Box.createRigidArea(new Dimension(0, 10)));
        }
        recentChatsPanel.revalidate();
        recentChatsPanel.repaint();
    }

    private void loadSpecificChat(File file) {
        chatBox.removeAll();
        try (Scanner scanner = new Scanner(file)) {
            String content = scanner.useDelimiter("\\Z").next();
            JsonArray history = JsonParser.parseString(content).getAsJsonArray();
            for (int i = 0; i < history.size(); i++) {
                JsonObject msg = history.get(i).getAsJsonObject();
                String text = msg.get("text").getAsString();
                boolean isUser = msg.get("isUser").getAsBoolean();
                chatBox.add(new ChatBubble(text, isUser));
                chatBox.add(Box.createRigidArea(new Dimension(0, 5)));
            }
            chatBox.revalidate();
            chatBox.repaint();
            scrollToBottom();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void saveChatHistory() {
        if (chatBox.getComponentCount() == 0) return;
        try {
            File folder = new File("chats/");
            if (!folder.exists()) folder.mkdir();
            String firstMsg = "New Chat";
            JsonArray history = new JsonArray();

            for (Component c : chatBox.getComponents()) {
                if (c instanceof ChatBubble) {
                    ChatBubble b = (ChatBubble) c;
                    String text = b.getTextArea().getText();
                    if (firstMsg.equals("New Chat")) firstMsg = text.replaceAll("[^a-zA-Z0-String 0-9]", " ").trim();
                    JsonObject obj = new JsonObject();
                    obj.addProperty("text", text);
                    obj.addProperty("isUser", b.getAlignmentX() == Component.RIGHT_ALIGNMENT);
                    history.add(obj);
                }
            }
            String fileName = (firstMsg.length() > 20 ? firstMsg.substring(0, 20) : firstMsg) + ".json";
            try (FileWriter writer = new FileWriter(new File(folder, fileName))) {
                writer.write(history.toString());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void startNewChat() {
        saveChatHistory();
        chatBox.removeAll();
        chatBox.add(new ChatBubble("Hello! How can I help you today?", false));
        updateRecentChatsUI();
        chatBox.revalidate();
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            JScrollBar vertical = ((JScrollPane)chatBox.getParent().getParent()).getVerticalScrollBar();
            vertical.setValue(vertical.getMaximum());
        });
    }

    private void finishGeneration() {
        SwingUtilities.invokeLater(() -> {
            chatInput.setEnabled(true);
            sendButton.setEnabled(true);
            sendButton.setText(">");
            chatInput.requestFocusInWindow();
            chatBox.revalidate();
            chatBox.repaint();
            scrollToBottom();
        });
    }

    private void addSidebarSection(JPanel p, String title, JComponent comp) {
        JLabel l = new JLabel(title);
        l.setFont(new Font("Segoe UI", Font.BOLD, 12));
        l.setForeground(Color.GRAY);
        l.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(l);
        p.add(Box.createRigidArea(new Dimension(0, 10)));
        p.add(comp);
    }

    private void autoAddSidebarLabel(JPanel panel, String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("Segoe UI", Font.BOLD, 11));
        l.setForeground(new Color(120, 120, 120));
        l.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(l);
        panel.add(Box.createRigidArea(new Dimension(0, 8)));
    }

    private void updateStatus(String text) {
        if (aiStatusLabel != null) aiStatusLabel.setText(text);
        else System.out.println("Status Update: " + text);
    }

    private void startNewTimer() {
        if (userSelectedTime <= 0) return;
        if (quizTimer != null) quizTimer.stop();

        secondsRemaining = userSelectedTime;
        clockTimer.setRunning(true);

        quizTimer = new javax.swing.Timer(1000, e -> {
            secondsRemaining--;
            clockTimer.setSeconds(secondsRemaining);
            if (secondsRemaining <= 0) {
                quizTimer.stop();
                clockTimer.setRunning(false);
                handleTimeout();
            }
        });
        quizTimer.start();
    }

    private void handleTimeout() {
        JOptionPane.showMessageDialog(this, "Time's up!");
        checkAnswer("TIMEOUT");
    }

    private void attachVoice(JButton btn) {
        btn.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseEntered(java.awt.event.MouseEvent e) {
                String cleanText = btn.getText().replaceAll("<[^>]*>", "").trim();
                if (!cleanText.equals("-")) tts.speak(cleanText);
            }
        });
    }

    private QuizOptionButton createOptionButton(String text, Color uniqueColor) {
        QuizOptionButton btn = new QuizOptionButton(text, uniqueColor);
        btn.setEnabled(false);
        return btn;
    }

    private void checkAnswer(QuizOptionButton selectedBtn) {
        handleAnswerSelection(selectedBtn.getText(), selectedBtn);
    }

    private void checkAnswer(String selectedText) {
        handleAnswerSelection(selectedText, null);
    }

    private void handleAnswerSelection(String selectedText, QuizOptionButton selectedBtn) {
        if (quizTimer != null) quizTimer.stop();
        if (currentQuestion == null) return;

        currentQuestion.userProvidedAnswer = selectedText;
        sessionLog.add(currentQuestion);

        boolean isCorrect = selectedText.equals(currentQuestion.correctAnswer);
        float score = isCorrect ? 1.0f : 0.0f;
        if (!isCorrect && !reviewFlashcards.contains(currentQuestion)) {
            reviewFlashcards.add(currentQuestion);
        }

        studentHistory.add(score);
        updateAI(score);
        removeQuestionFromPools(currentQuestion);

        btnA.setEnabled(false); btnB.setEnabled(false);
        btnC.setEnabled(false); btnD.setEnabled(false);

        if (isCorrect) {
            selectedBtn.setCorrectGlow();
        } else {
            if (selectedBtn != null) selectedBtn.startErrorBlink();
            revealCorrectAnswer();
        }

        javax.swing.Timer transitionTimer = new javax.swing.Timer(1500, e -> {
            SwingUtilities.invokeLater(() -> loadNextQuestion(this.currentLevel));
        });
        transitionTimer.setRepeats(false);
        transitionTimer.start();
    }

    private void revealCorrectAnswer() {
        String correct = currentQuestion.correctAnswer;
        if (btnA.getText().contains(correct)) btnA.setCorrectGlow();
        else if (btnB.getText().contains(correct)) btnB.setCorrectGlow();
        else if (btnC.getText().contains(correct)) btnC.setCorrectGlow();
        else if (btnD.getText().contains(correct)) btnD.setCorrectGlow();
    }

    private void showPerformanceReport() {
        if (sessionLog.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No data to generate report.");
            return;
        }

        long total = sessionLog.size();
        long correctCount = sessionLog.stream()
                .filter(q -> q.userProvidedAnswer.replaceAll("<[^>]*>", "").trim()
                        .equalsIgnoreCase(q.correctAnswer.replaceAll("<[^>]*>", "").trim()))
                .count();

        double accuracy = (double) correctCount / total * 100;
        String grade;
        Color gradeColor;
        if (accuracy >= 90) { grade = "A+"; gradeColor = new Color(46, 204, 113); }
        else if (accuracy >= 75) { grade = "B"; gradeColor = new Color(52, 152, 219); }
        else if (accuracy >= 50) { grade = "C"; gradeColor = new Color(230, 126, 34); }
        else { grade = "D"; gradeColor = new Color(231, 76, 60); }

        JDialog reportDialog = new JDialog(this, "Student Report Card", true);
        reportDialog.setSize(1000, 650);
        reportDialog.setLocationRelativeTo(this);
        reportDialog.setLayout(new BorderLayout());

        JPanel header = new JPanel(new GridLayout(1, 2));
        header.setBackground(new Color(30, 30, 30));
        header.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        JLabel gradeLabel = new JLabel(grade, SwingConstants.CENTER);
        gradeLabel.setFont(new Font("Serif", Font.BOLD, 100));
        gradeLabel.setForeground(gradeColor);
        gradeLabel.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(gradeColor, 2), "FINAL GRADE", 0, 0, null, Color.GRAY));

        String statsHtml = "<html><body style='font-family:Segoe UI; color:white;'>" +
                "<h2 style='margin:0;'>PERFORMANCE SUMMARY</h2><br>" +
                "<b>Subject:</b> " + selectedSubject + "<br>" +
                "<b>Total Questions:</b> " + total + "<br>" +
                "<b>Correct Answers:</b> " + correctCount + "<br>" +
                "<b>Accuracy:</b> " + String.format("%.1f%%", accuracy) +
                "</body></html>";
        JLabel statsLabel = new JLabel(statsHtml);

        header.add(gradeLabel);
        header.add(statsLabel);

        String[] columns = {"Status", "Topic / Question", "Your Choice", "Correct Answer"};
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };

        for (QuizItem q : sessionLog) {
            String userAns = q.userProvidedAnswer.replaceAll("<[^>]*>", "").trim();
            String correctAns = q.correctAnswer.replaceAll("<[^>]*>", "").trim();
            boolean isCorrect = userAns.equalsIgnoreCase(correctAns);
            model.addRow(new Object[]{ isCorrect ? "✔ PASS" : "✘ FAIL", q.displaySentence, userAns, correctAns });
        }

        JTable table = new JTable(model) {
            @Override
            public Component prepareRenderer(javax.swing.table.TableCellRenderer renderer, int row, int column) {
                Component c = super.prepareRenderer(renderer, row, column);
                if (c instanceof JComponent) {
                    Object value = getValueAt(row, column);
                    if (value != null) {
                        ((JComponent) c).setToolTipText("<html><p style='width: 300px;'>" + value.toString() + "</p></html>");
                    }
                }
                return c;
            }
        };

        table.setRowHeight(35);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        table.setBackground(new Color(45, 45, 45));
        table.setForeground(Color.WHITE);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

        for (int column = 0; column < table.getColumnCount(); column++) {
            javax.swing.table.TableColumn tableColumn = table.getColumnModel().getColumn(column);
            int preferredWidth = tableColumn.getMinWidth();
            int maxWidthThreshold = (column == 1) ? 500 : 250;

            javax.swing.table.TableCellRenderer headerRenderer = table.getTableHeader().getDefaultRenderer();
            Component headerComp = headerRenderer.getTableCellRendererComponent(table, tableColumn.getHeaderValue(), false, false, 0, column);
            preferredWidth = Math.max(preferredWidth, headerComp.getPreferredSize().width + 25);

            for (int row = 0; row < table.getRowCount(); row++) {
                javax.swing.table.TableCellRenderer cellRenderer = table.getCellRenderer(row, column);
                Component cellComp = table.prepareRenderer(cellRenderer, row, column);
                preferredWidth = Math.max(preferredWidth, cellComp.getPreferredSize().width + 25);
                if (preferredWidth >= maxWidthThreshold) {
                    preferredWidth = maxWidthThreshold;
                    break;
                }
            }
            tableColumn.setPreferredWidth(preferredWidth);
        }

        table.getColumnModel().getColumn(0).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                if (value != null && value.toString().contains("PASS")) {
                    c.setForeground(new Color(46, 204, 113));
                    setFont(getFont().deriveFont(Font.BOLD));
                } else {
                    c.setForeground(new Color(231, 76, 60));
                    setFont(getFont().deriveFont(Font.BOLD));
                }
                setHorizontalAlignment(JLabel.CENTER);
                return c;
            }
        });

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.getViewport().setBackground(new Color(35, 35, 35));
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);

        JButton closeBtn = new JButton("CLOSE REPORT");
        closeBtn.addActionListener(e -> reportDialog.dispose());

        JPanel footer = new JPanel();
        footer.setBackground(new Color(25, 25, 25));
        footer.add(closeBtn);

        reportDialog.add(header, BorderLayout.NORTH);
        reportDialog.add(scrollPane, BorderLayout.CENTER);
        reportDialog.add(footer, BorderLayout.SOUTH);
        reportDialog.setVisible(true);
    }

    private void removeQuestionFromPools(QuizItem q) {
        askedQuestionIDs.add(q.id);
        easyQuestions.removeIf(item -> item.id.equals(q.id));
        easyMediumQuestions.removeIf(item -> item.id.equals(q.id));
        mediumQuestions.removeIf(item -> item.id.equals(q.id));
        mediumHardQuestions.removeIf(item -> item.id.equals(q.id));
        hardQuestions.removeIf(item -> item.id.equals(q.id));
        expertQuestions.removeIf(item -> item.id.equals(q.id));
    }

    private void updateAI(float score) {
        float probability = 0.5f;
        try {
            if (predictor != null && !studentHistory.isEmpty()) {
                float[] historyArray = new float[studentHistory.size()];
                for (int i = 0; i < studentHistory.size(); i++) {
                    historyArray[i] = studentHistory.get(i);
                }
                probability = predictor.predict(historyArray);
            }
        } catch (Exception e) {
            System.err.println("AI Prediction Error: " + e.getMessage());
            probability = 0.5f;
        }

        int percent = (int) (probability * 100);
        if (circleMastery != null) circleMastery.setProgress(percent);

        String targetLevel;
        Color statusColor;
        if (percent < 15) {
            targetLevel = "EASY";
            statusColor = new Color(46, 204, 113);
        } else if (percent < 30) {
            targetLevel = "EASY-MEDIUM";
            statusColor = new Color(171, 235, 198);
        } else if (percent < 50) {
            targetLevel = "MEDIUM";
            statusColor = new Color(241, 196, 15);
        } else if (percent < 70) {
            targetLevel = "MEDIUM-HARD";
            statusColor = new Color(230, 126, 34);
        } else if (percent < 85) {
            targetLevel = "HARD";
            statusColor = new Color(231, 76, 60);
        } else {
            targetLevel = "EXPERT";
            statusColor = new Color(155, 89, 182);
        }

        if (aiStatusLabel != null) {
            aiStatusLabel.setForeground(statusColor);
            aiStatusLabel.setText("Status: " + targetLevel + " (" + percent + "%)");
        }
        this.currentLevel = targetLevel;
    }

    private void loadNextQuestion(String targetLevel) {
        int userLimit = (int) questionCountSpinner.getValue();
        if (questionCounter >= userLimit) {
            finishQuiz();
            return;
        }

        List<QuizItem> pool = getPoolByLevel(targetLevel);
        if (pool == null || pool.isEmpty()) pool = findFirstAvailablePool(targetLevel);
        if (pool == null || pool.isEmpty()) {
            finishQuiz();
            return;
        }

        resetButtonStyles();
        questionCounter++;
        currentQuestion = pool.get(0);
        difficultyLabel.setText("Question #" + questionCounter + " of " + userLimit + " | Level: " + targetLevel);

        questionArea.setText(currentQuestion.questionText);
        tts.speak("Question " + questionCounter + ". " + currentQuestion.questionText);
        QuizOptionButton[] buttons = {btnA, btnB, btnC, btnD};
        for (int i = 0; i < buttons.length; i++) {
            buttons[i].setEnabled(true);
            if (currentQuestion.options.size() > i) {
                buttons[i].setText(currentQuestion.options.get(i));
            }
        }

        if (userSelectedTime > 0) startNewTimer();
        else timerLabel.setText("Timer: Off");
    }

    private List<QuizItem> getPoolByLevel(String level) {
        switch (level) {
            case "EXPERT":      return expertQuestions;
            case "HARD":        return hardQuestions;
            case "MEDIUM-HARD": return mediumHardQuestions;
            case "MEDIUM":      return mediumQuestions;
            case "EASY-MEDIUM": return easyMediumQuestions;
            case "EASY":        return easyQuestions;
            default:            return easyQuestions;
        }
    }

    private List<QuizItem> findFirstAvailablePool(String preferredLevel) {
        String[] levels = {"EXPERT", "HARD", "MEDIUM-HARD", "MEDIUM", "EASY-MEDIUM", "EASY"};
        for (String lvl : levels) {
            List<QuizItem> p = getPoolByLevel(lvl);
            if (p != null && !p.isEmpty()) return p;
        }
        return null;
    }

    private void finishQuiz() {
        questionArea.setText("\n\n    QUESTIONS ARE OVER! \n\n   You have completed all valid questions from this page.\n   Please scan a new page or exit.");
        difficultyLabel.setText("Session Complete");
        btnA.setEnabled(false); btnB.setEnabled(false); btnC.setEnabled(false); btnD.setEnabled(false);
        btnA.setText("-"); btnB.setText("-"); btnC.setText("-"); btnD.setText("-");
        JOptionPane.showMessageDialog(this, "Great job! You've finished this section.");
    }

    private void performScan() {
        SwingUtilities.invokeLater(() -> {
            selectedSubject = (String) subjectDropdown.getSelectedItem();
            currentBannedTopics = SUBJECT_BAN_LISTS.get(selectedSubject);
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Select Textbook (PDF or Images)");
            chooser.setFileFilter(new FileNameExtensionFilter("Documents (PDF, JPG, PNG)", "pdf", "jpg", "png", "jpeg"));

            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                File selectedFile = chooser.getSelectedFile();
                difficultyLabel.setText("Initializing Engine...");
                questionCounter = 0;
                currentQuestion = null;

                new Thread(() -> {
                    try {
                        SwingUtilities.invokeLater(() -> difficultyLabel.setText("Reading Document..."));
                        StringBuilder extractedText = new StringBuilder();
                        String fileName = selectedFile.getName().toLowerCase();

                        if (fileName.endsWith(".pdf")) {
                            extractedText.append(processPDF(selectedFile));
                        } else {
                            displayImage(selectedFile);
                            File cleanFile = cleanImage(selectedFile);
                            Tesseract tesseract = new Tesseract();
                            tesseract.setDatapath("tessdata");
                            extractedText.append(tesseract.doOCR(cleanFile));
                        }

                        SwingUtilities.invokeLater(() -> difficultyLabel.setText("AI is generating questions..."));
                        generateMCQ(extractedText.toString());

                        SwingUtilities.invokeLater(() -> {
                            clockTimer.setSeconds(userSelectedTime);
                            clockTimer.setRunning(true);
                            difficultyLabel.setText("Quiz Started | Time: " + (userSelectedTime/60) + "m");
                        });
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        SwingUtilities.invokeLater(() -> difficultyLabel.setText("Scan Error: " + ex.getMessage()));
                    }
                }).start();
            }
        });
    }

    private void startTeacherWorkflow(String title, int eCount, int mCount, int hCount) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select Source Textbook");
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File selectedFile = chooser.getSelectedFile();
        JDialog progressDialog = new JDialog(this, "PaLO - Generating Quiz", true);
        JLabel statusMsg = new JLabel("Extracting text from document...", SwingConstants.CENTER);
        statusMsg.setBorder(BorderFactory.createEmptyBorder(20,20,20,20));
        progressDialog.add(statusMsg);
        progressDialog.setSize(400, 150);
        progressDialog.setLocationRelativeTo(this);

        new Thread(() -> {
            try {
                String extractedText = processPDF(selectedFile);
                SwingUtilities.invokeLater(() -> statusMsg.setText("AI is generating questions (this may take a minute)..."));
                List<QuizItem> exportList = new ArrayList<>();

                if (eCount > 0) fetchForExport(extractedText, "EASY", eCount, exportList);
                if (mCount > 0) fetchForExport(extractedText, "MEDIUM", mCount, exportList);
                if (hCount > 0) fetchForExport(extractedText, "HARD", hCount, exportList);

                if (exportList.isEmpty()) throw new Exception("AI failed to generate valid JSON. Check local Ollama console.");

                SwingUtilities.invokeLater(() -> statusMsg.setText("Creating PDF..."));
                String savePath = generatePDF(exportList, title);

                SwingUtilities.invokeLater(() -> {
                    progressDialog.dispose();
                    JOptionPane.showMessageDialog(this,
                            "Successfully created PDF!\nSaved at: " + savePath,
                            "Generation Complete", JOptionPane.INFORMATION_MESSAGE);
                });
            } catch (Exception ex) {
                ex.printStackTrace();
                SwingUtilities.invokeLater(() -> {
                    progressDialog.dispose();
                    JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage(), "Generation Failed", JOptionPane.ERROR_MESSAGE);
                });
            }
        }).start();
        progressDialog.setVisible(true);
    }

    private void fetchForExport(String context, String diff, int count, List<QuizItem> masterList) throws Exception {
        masterList.addAll(fetchQuestionsFromAI(context, diff, count));
    }

    private String generatePDF(List<QuizItem> items, String title) throws Exception {
        String userHome = System.getProperty("user.home");
        File dir = new File(userHome, "Documents/PaLO_Quizzes");
        if (!dir.exists()) dir.mkdirs();
        File pdfFile = new File(dir, title.replaceAll("[^a-zA-Z0-9]", "_") + ".pdf");

        try (org.apache.pdfbox.pdmodel.PDDocument doc = new org.apache.pdfbox.pdmodel.PDDocument()) {
            org.apache.pdfbox.pdmodel.PDPage page = new org.apache.pdfbox.pdmodel.PDPage();
            doc.addPage(page);

            final float margin = 50;
            final float startY = 750;
            float y = startY;
            String currentDiff = "";
            int questionNumber = 1;

            org.apache.pdfbox.pdmodel.PDPageContentStream content = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
            content.beginText();
            content.setFont(org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA_BOLD, 18);
            content.newLineAtOffset(margin, y);
            content.showText(title.toUpperCase());
            content.endText();
            y -= 40;

            for (QuizItem item : items) {
                if (!item.originalContext.equals(currentDiff)) {
                    currentDiff = item.originalContext;
                    questionNumber = 1;
                    y -= 15;
                    if (y < 100) {
                        content.close();
                        page = new org.apache.pdfbox.pdmodel.PDPage();
                        doc.addPage(page);
                        content = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                        y = startY;
                    }
                    content.beginText();
                    content.setFont(org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA_BOLD, 14);
                    content.newLineAtOffset(margin, y);
                    content.showText("SECTION: " + currentDiff + " QUESTIONS");
                    content.endText();
                    y -= 25;
                }

                if (y < 120) {
                    content.close();
                    page = new org.apache.pdfbox.pdmodel.PDPage();
                    doc.addPage(page);
                    content = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                    y = startY;
                }

                content.beginText();
                content.setFont(org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA_BOLD, 11);
                content.newLineAtOffset(margin, y);
                String fullQuestionText = questionNumber + ". " + item.questionText;

                if (fullQuestionText.length() > 95) {
                    content.showText(fullQuestionText.substring(0, 90));
                    y -= 15;
                    content.endText();
                    content.beginText();
                    content.newLineAtOffset(margin + 15, y);
                    content.showText(fullQuestionText.substring(90));
                } else {
                    content.showText(fullQuestionText);
                }
                content.endText();
                y -= 18;

                content.setFont(org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA, 10);
                for (String opt : item.options) {
                    content.beginText();
                    content.newLineAtOffset(margin + 20, y);
                    content.showText(opt);
                    content.endText();
                    y -= 14;
                }
                y -= 12;
                questionNumber++;
            }
            content.close();
            doc.save(pdfFile);
        }
        return pdfFile.getAbsolutePath();
    }

    private void stopZenMusic() {
        if (zenClip != null && zenClip.isRunning()) {
            zenClip.stop();
            zenClip.close();
        }
    }

    private List<QuizItem> fetchQuestionsFromAI(String context, String diff, int count) throws Exception {
        List<QuizItem> items = new ArrayList<>();
        String prompt = "Generate exactly " + count + " MCQs based on the provided text. Difficulty: " + diff + ". " +
                "Rule: Ensure the 'correctAnswer' is factually accurate based on the text.\n" +
                "CRITICAL: Provide exactly 4 unique options. Do NOT include numbers like '1.' or letters like 'A' or 'A.' or 'A)' inside the option text strings. " +
                "Return JSON array ONLY: [{\"question\":\"...\", \"options\":[\"Option text 1\",\"Option text 2\",\"Option text 3\",\"Option text 4\"], \"correctAnswer\":\"(Exact text)\"}]";

        String rawResponse = llamaConnection.generateMCQs(context, prompt, count);
        String jsonResponse = cleanAiJsonResponse(rawResponse);

        try {
            JsonArray questionsArray = JsonParser.parseString(jsonResponse).getAsJsonArray();
            for (int i = 0; i < questionsArray.size(); i++) {
                JsonObject qObj = questionsArray.get(i).getAsJsonObject();
                String question = qObj.get("question").getAsString();
                String rawCorrect = qObj.get("correctAnswer").getAsString();
                JsonArray optsArray = qObj.get("options").getAsJsonArray();

                List<String> rawOptions = new ArrayList<>();
                for (int j = 0; j < optsArray.size(); j++) rawOptions.add(optsArray.get(j).getAsString());

                while(rawOptions.size() < 4) rawOptions.add("N/A");
                if(rawOptions.size() > 4) rawOptions = rawOptions.subList(0, 4);

                Collections.shuffle(rawOptions);
                List<String> labeledOptions = new ArrayList<>();
                String finalLabeledAnswer = "";
                char label = 'A';
                for (String optText : rawOptions) {
                    String fullOpt = label + ". " + optText;
                    labeledOptions.add(fullOpt);
                    if (optText.equalsIgnoreCase(rawCorrect)) finalLabeledAnswer = fullOpt;
                    label++;
                }
                if (finalLabeledAnswer.isEmpty()) finalLabeledAnswer = labeledOptions.get(0);
                items.add(new QuizItem(question, question, finalLabeledAnswer, labeledOptions, diff));
            }
        } catch (Exception e) {
            throw new Exception("AI Logic/Parsing Failed: " + e.getMessage());
        }
        return items;
    }

    private String processPDF(File pdfFile) throws Exception {
        StringBuilder pdfText = new StringBuilder();
        try (org.apache.pdfbox.pdmodel.PDDocument document = org.apache.pdfbox.pdmodel.PDDocument.load(pdfFile)) {
            org.apache.pdfbox.rendering.PDFRenderer pdfRenderer = new org.apache.pdfbox.rendering.PDFRenderer(document);
            Tesseract tesseract = new Tesseract();
            tesseract.setDatapath("tessdata");

            for (int i = 0; i < document.getNumberOfPages(); i++) {
                final int pageNum = i + 1;
                SwingUtilities.invokeLater(() -> difficultyLabel.setText("Scanning Page " + pageNum + "..."));
                org.apache.pdfbox.text.PDFTextStripper stripper = new org.apache.pdfbox.text.PDFTextStripper();
                stripper.setStartPage(pageNum);
                stripper.setEndPage(pageNum);
                String text = stripper.getText(document);

                if (text.trim().isEmpty()) {
                    BufferedImage bim = pdfRenderer.renderImageWithDPI(i, 300);
                    text = tesseract.doOCR(bim);
                }
                pdfText.append(text).append("\n");
            }
        }
        return pdfText.toString();
    }

    private void displayImage(File file) {
        try {
            BufferedImage img = ImageIO.read(file);
            int newWidth = 600;
            int newHeight = (int) ((double)img.getHeight() / img.getWidth() * newWidth);
            Image scaled = img.getScaledInstance(newWidth, newHeight, Image.SCALE_SMOOTH);
            imageViewer.setIcon(new ImageIcon(scaled));
            imageViewer.setText("");
        } catch (Exception e) {}
    }

    private File cleanImage(File source) {
        try {
            BufferedImage img = ImageIO.read(source);
            BufferedImage gray = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
            Graphics g = gray.getGraphics();
            g.drawImage(img, 0, 0, null);
            g.dispose();
            File temp = File.createTempFile("ocr_clean", ".png");
            ImageIO.write(gray, "png", temp);
            return temp;
        } catch (Exception e) { return source; }
    }

    private void generateMCQ(String rawText) throws Exception {
        easyQuestions.clear(); hardQuestions.clear(); askedQuestionIDs.clear();
        String processedText = cleanGarbage(rawText);
        if (processedText.length() > 3000) processedText = processedText.substring(0, 3000);
        int totalTarget = (int) questionCountSpinner.getValue();
        final String textToProcess = processedText;
        final int countToFetch = totalTarget;

        new Thread(() -> {
            try {
                List<QuizItem> easyBatch = fetchQuestionsFromAI(textToProcess, "EASY", countToFetch / 2);
                List<QuizItem> hardBatch = fetchQuestionsFromAI(textToProcess, "HARD", countToFetch / 2);
                easyQuestions.addAll(easyBatch);
                hardQuestions.addAll(hardBatch);
                SwingUtilities.invokeLater(() -> {
                    if (currentQuestion == null && !easyQuestions.isEmpty()) loadNextQuestion("EASY");
                    updateStatus("AI Engine: Loaded " + (easyQuestions.size() + hardQuestions.size()) + " questions.");
                });
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> difficultyLabel.setText("AI Error: " + e.getMessage()));
            }
        }).start();
    }

    private String cleanAiJsonResponse(String raw) {
        String cleaned = raw.trim();
        if (cleaned.contains("```")) cleaned = cleaned.replaceAll("```json", "").replaceAll("```", "").trim();
        int firstBracket = cleaned.indexOf("[");
        int lastBracket = cleaned.lastIndexOf("]");
        if (firstBracket != -1 && lastBracket != -1 && lastBracket > firstBracket) {
            return cleaned.substring(firstBracket, lastBracket + 1);
        }
        return cleaned;
    }

    private String cleanGarbage(String text) {
        String cleaned = text.replaceAll("(?i)\\b\\d{1,2}-[a-z]{3}-\\d{2,4}\\b", "");
        cleaned = cleaned.replaceAll("(?i)\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM)?\\b", "");
        cleaned = cleaned.replaceAll("(?i)\\b(?:chapter|indd|reprint|page|edition|version)\\b", "");
        cleaned = cleaned.replaceAll("\\d{4}-\\d{2,4}", "");
        return cleaned.trim();
    }

    private void saveProgress() {
        try {
            StringBuilder sb = new StringBuilder();
            for (Float score : studentHistory) sb.append(score).append(",");
            FileWriter writer = new FileWriter("tutor_save.txt");
            writer.write(sb.toString());
            writer.close();
        } catch (Exception e) {}
    }

    private void loadProgress() {
        try {
            File saveFile = new File("tutor_save.txt");
            if (!saveFile.exists()) return;
            Scanner scanner = new Scanner(saveFile);
            if (scanner.hasNext()) {
                String[] scores = scanner.next().split(",");
                studentHistory.clear();
                for (String s : scores) if (!s.isEmpty()) studentHistory.add(Float.parseFloat(s));
                updateAI(0);
            }
            scanner.close();
        } catch (Exception e) {}
    }

    // ================== FIXED DASHBOARD (Flexible Mastery + Safe Drawing) ==================
    private class PaLOHomePage extends JDialog {
        private final Color SIDEBAR_BG = new Color(30, 80, 180);
        private final Color CONTENT_BG = new Color(28, 28, 28);
        private final Color PILL_COLOR = new Color(33, 150, 243);
        private JLabel dynamicDisplayLabel;
        private int displayStep = 0;
        private java.util.List<SidebarItem> sidebarButtons = new java.util.ArrayList<>();
        private JPanel mainCenterContainer;
        private CardLayout viewSwitcher= new CardLayout();

        public PaLOHomePage(Frame owner) {
            super(owner, false);
            setUndecorated(false);
            setTitle("PaLO - Student Dashboard");
            setSize(1280, 800);
            setLocationRelativeTo(null);
            setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

            addWindowListener(new java.awt.event.WindowAdapter() {
                public void windowClosing(java.awt.event.WindowEvent e) {
                    if (getOwner() != null && questionCounter > 0) closeAndSwitch();
                    else {
                        if (JOptionPane.showConfirmDialog(null, "Exit PaLO entirely?", "Confirm", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                            saveProgress(); System.exit(0);
                        }
                    }
                }
            });

            JPanel mainLayout = new JPanel(new BorderLayout());
            mainLayout.setBackground(CONTENT_BG);

            JPanel sidebar = new JPanel();
            sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
            sidebar.setBackground(SIDEBAR_BG);
            sidebar.setPreferredSize(new Dimension(260, 0));
            sidebar.setBorder(BorderFactory.createEmptyBorder(40, 20, 40, 20));

            try {
                File logoFile = new File("logo.png");
                if (logoFile.exists()) {
                    java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(logoFile);
                    java.awt.Image scaledImg = img.getScaledInstance(100, 100, java.awt.Image.SCALE_SMOOTH);
                    JLabel logoLabel = new JLabel(new ImageIcon(scaledImg));
                    logoLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
                    sidebar.add(logoLabel);
                    sidebar.add(Box.createRigidArea(new Dimension(0, 15)));
                }
            } catch (Exception ex) {
                System.err.println("Could not load sidebar logo: " + ex.getMessage());
            }

            JLabel brandLabel = new JLabel("<html><span style='font-size:24px;color:white;font-weight:bold;'>PaLO</span><br><span style='font-size:13px;color:#AACCBB;'>Adaptive Tutor</span></html>");
            brandLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            sidebar.add(brandLabel);
            sidebar.add(Box.createRigidArea(new Dimension(0, 50)));
            addSidebarBtn(sidebar, "Home", true, e -> { });
            addSidebarBtn(sidebar, "Offline Scan Mode", false, e -> { isChatMode=false; isAudioMode=false; closeAndSwitch(); });
            addSidebarBtn(sidebar, "Deep Focus Mode", false, e -> {
                OfflineTutorApp mainApp = (OfflineTutorApp) getOwner();
                if (mainApp != null) {
                    mainApp.switchToFocusMode();
                    mainApp.setLocationRelativeTo(null);
                    mainApp.setVisible(true);
                }
                this.dispose();
            });

            addSidebarBtn(sidebar, "Talk to AI", false, e -> { isChatMode=true; isAudioMode=false; closeAndSwitch(); });
            addSidebarBtn(sidebar, "Quiz Generator", false, e -> {
                TeacherQuizConfigDialog dialog = new TeacherQuizConfigDialog((Frame)getOwner());
                dialog.setVisible(true);
            });
            addSidebarBtn(sidebar, "FlashCard Generator", false, e -> {
                startFlashcardWorkflow();
            });
            sidebar.add(Box.createVerticalGlue());

            JButton settingsBtn = createSimpleLinkBtn("Settings");
            settingsBtn.addActionListener(e -> openSettings());
            sidebar.add(settingsBtn);
            sidebar.add(Box.createRigidArea(new Dimension(0, 15)));

            JButton exitBtn = createSimpleLinkBtn("Exit Application");
            exitBtn.addActionListener(e -> { saveProgress(); System.exit(0); });
            sidebar.add(exitBtn);

            JPanel contentPanel = new JPanel(new BorderLayout(25, 25));
            contentPanel.setBackground(CONTENT_BG);
            contentPanel.setBorder(BorderFactory.createEmptyBorder(30, 30, 30, 30));

            JPanel topBar = new JPanel(new BorderLayout());
            topBar.setOpaque(false);

            java.util.Calendar c = java.util.Calendar.getInstance();
            int h = c.get(java.util.Calendar.HOUR_OF_DAY);
            final String greeting = (h < 12) ? "Good Morning" : ((h < 17) ? "Good Afternoon" : "Good Evening");

            String rawName = System.getProperty("user.name");
            final String userName = (rawName != null && !rawName.isEmpty()) ?
                    rawName.substring(0, 1).toUpperCase() + rawName.substring(1) : "Student";

            JLabel welcome = new JLabel("<html><font color='#888888'>" + greeting + ",</font><br><font size='6' color='white'><b>" + userName + "</b></font></html>");
            topBar.add(welcome, BorderLayout.WEST);

            JPanel topRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 20, 0));
            topRight.setOpaque(false);

            JButton eyeBtn = new JButton("\uD83D\uDC41");
            eyeBtn.setFont(new Font("Segoe UI Symbol", Font.PLAIN, 22));
            eyeBtn.setContentAreaFilled(false);
            eyeBtn.setBorderPainted(false);
            eyeBtn.setFocusPainted(false);
            eyeBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));

            // Initial eye button state configuration
            OfflineTutorApp initApp = (OfflineTutorApp) getOwner();
            boolean isDarkInit = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
            if (initApp != null && initApp.isSpeechEnabled()) {
                eyeBtn.setForeground(new Color(33, 150, 243));
                eyeBtn.setToolTipText("Voice: ON");
            } else {
                eyeBtn.setForeground(isDarkInit ? Color.WHITE : Color.BLACK);
                eyeBtn.setToolTipText("Voice: OFF");
            }

            eyeBtn.addActionListener(e -> {
                OfflineTutorApp mainApp = (OfflineTutorApp) getOwner();
                if (mainApp != null) {
                    mainApp.setSpeechEnabled(!mainApp.isSpeechEnabled());
                    boolean isDarkScope = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    if (mainApp.isSpeechEnabled()) {
                        eyeBtn.setForeground(new Color(33, 150, 243));
                        eyeBtn.setToolTipText("Voice: ON");
                        mainApp.getTTS().speak("Voice assisted mode enabled");
                    } else {
                        eyeBtn.setForeground(isDarkScope ? Color.WHITE : Color.BLACK);
                        eyeBtn.setToolTipText("Voice: OFF");
                    }
                }
            });
            topRight.add(eyeBtn);

            dynamicDisplayLabel = new JLabel();
            dynamicDisplayLabel.setForeground(Color.WHITE);
            dynamicDisplayLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
            startDisplayTimer();
            topRight.add(dynamicDisplayLabel);

            JButton themeBtn = new JButton("\u2600");
            themeBtn.setFont(new Font("Segoe UI Symbol", Font.PLAIN, 22));
            themeBtn.setForeground(Color.WHITE);
            themeBtn.setContentAreaFilled(false);
            themeBtn.setBorderPainted(false);
            themeBtn.setFocusPainted(false);
            themeBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            themeBtn.setToolTipText("Toggle Light/Dark Theme");

            themeBtn.addActionListener(e -> {
                try {
                    boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    OfflineTutorApp mainApp = (OfflineTutorApp) getOwner();

                    if (isDark) {
                        UIManager.setLookAndFeel(new com.formdev.flatlaf.FlatLightLaf());
                        themeBtn.setText("\uD83C\uDF19");
                        themeBtn.setForeground(Color.BLACK);
                        dynamicDisplayLabel.setForeground(Color.BLACK);
                        welcome.setText("<html><font color='#888888'>" + greeting + ",</font><br><font size='6' color='black'><b>"+userName+"</b></font></html>");
                        mainLayout.setBackground(new Color(245, 245, 250));
                        contentPanel.setBackground(new Color(245, 245, 250));

                        // Theme handling logic for voice toggle
                        if (mainApp != null && !mainApp.isSpeechEnabled()) {
                            eyeBtn.setForeground(Color.BLACK);
                        }
                    } else {
                        UIManager.setLookAndFeel(new com.formdev.flatlaf.FlatDarkLaf());
                        themeBtn.setText("\u2600");
                        themeBtn.setForeground(Color.WHITE);
                        dynamicDisplayLabel.setForeground(Color.WHITE);
                        welcome.setText("<html><font color='#888888'>" + greeting + ",</font><br><font size='6' color='white'><b>"+userName+"</b></font></html>");
                        mainLayout.setBackground(CONTENT_BG);
                        contentPanel.setBackground(CONTENT_BG);

                        // Theme handling logic for voice toggle
                        if (mainApp != null && !mainApp.isSpeechEnabled()) {
                            eyeBtn.setForeground(Color.WHITE);
                        }
                    }

                    if (mainApp != null) {
                        mainApp.syncThemeBackgrounds();
                    }
                    SwingUtilities.updateComponentTreeUI(this);
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            });

            topRight.add(themeBtn);
            topBar.add(topRight, BorderLayout.EAST);
            contentPanel.add(topBar, BorderLayout.NORTH);

            JPanel centerGrid = new JPanel(new GridBagLayout());
            centerGrid.setOpaque(false);
            GridBagConstraints gbc = new GridBagConstraints();

            JPanel leftCol = new JPanel(new BorderLayout(0, 25));
            leftCol.setOpaque(false);

            GlassCardPanel graphCard = new GlassCardPanel();
            graphCard.setLayout(new BorderLayout(15, 15));
            graphCard.setPreferredSize(new Dimension(0, 320));
            JLabel gTitle = new JLabel("Today's Performance") {
                protected void paintComponent(Graphics g) {
                    boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    setForeground(isDark ? Color.WHITE : Color.BLACK);
                    super.paintComponent(g);
                }
            };
            gTitle.setFont(new Font("Segoe UI", Font.BOLD, 16));
            graphCard.add(gTitle, BorderLayout.NORTH);
            graphCard.add(new DailyLineGraphPanel(), BorderLayout.CENTER);
            leftCol.add(graphCard, BorderLayout.CENTER);

            GlassCardPanel tableCard = new GlassCardPanel();
            tableCard.setLayout(new BorderLayout(10, 10));
            tableCard.setPreferredSize(new Dimension(0, 180));

            JLabel tTitle = new JLabel("Recently Used Files") {
                protected void paintComponent(Graphics g) {
                    boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    setForeground(isDark ? Color.WHITE : Color.BLACK);
                    super.paintComponent(g);
                }
            };
            tTitle.setFont(new Font("Segoe UI", Font.BOLD, 14));
            tableCard.add(tTitle, BorderLayout.NORTH);

            String[] cols = {"Date", "File Name", "Subject", "Qs"};
            DefaultTableModel model = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; }};
            model.addRow(new Object[]{"08 Feb 2026", "Physics_Refraction.pdf", "Physics", "24"});
            model.addRow(new Object[]{"07 Feb 2026", "DBMS_Unit2.png", "DBMS", "18"});
            model.addRow(new Object[]{"06 Feb 2026", "OS_Scheduling.pdf", "OS", "20"});
            JTable table = new JTable(model) {
                @Override
                protected void paintComponent(Graphics g) {
                    boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    setBackground(isDark ? new Color(35, 35, 35) : Color.WHITE);
                    setForeground(isDark ? Color.WHITE : Color.BLACK);
                    getTableHeader().setBackground(isDark ? new Color(45, 45, 45) : new Color(240, 240, 240));
                    getTableHeader().setForeground(isDark ? Color.WHITE : Color.BLACK);
                    if (getParent() instanceof JViewport) {
                        getParent().setBackground(isDark ? new Color(35, 35, 35) : Color.WHITE);
                    }
                    super.paintComponent(g);
                }
            };
            table.setRowHeight(28);
            table.setShowGrid(false);
            JScrollPane tsp = new JScrollPane(table);
            tsp.setBorder(BorderFactory.createEmptyBorder());
            tableCard.add(tsp, BorderLayout.CENTER);
            leftCol.add(tableCard, BorderLayout.SOUTH);

            gbc.gridx=0; gbc.gridy=0; gbc.weightx=0.68; gbc.weighty=1.0;
            gbc.fill=GridBagConstraints.BOTH; gbc.insets=new Insets(0,0,0,25);
            centerGrid.add(leftCol, gbc);

            JPanel rightCol = new JPanel(new GridBagLayout());
            rightCol.setOpaque(false);
            GridBagConstraints rc = new GridBagConstraints();

            GlassCardPanel masteryCard = new GlassCardPanel();
            masteryCard.setLayout(new BorderLayout());

            JLabel mTitle = new JLabel("Overall Mastery", SwingConstants.CENTER) {
                protected void paintComponent(Graphics g) {
                    boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    setForeground(isDark ? Color.GRAY : new Color(0, 0, 100));
                    super.paintComponent(g);
                }
            };
            masteryCard.add(mTitle, BorderLayout.NORTH);
            circleMastery.setPreferredSize(null);
            masteryCard.add(circleMastery, BorderLayout.CENTER);

            rc.gridx = 0; rc.gridy = 0;
            rc.weightx = 1.0;
            rc.weighty = 1.0;
            rc.fill = GridBagConstraints.BOTH;
            rc.insets = new Insets(0, 0, 25, 0);
            rightCol.add(masteryCard, rc);

            GlassCardPanel calCard = new GlassCardPanel();
            calCard.setLayout(new BorderLayout());
            calCard.setPreferredSize(new Dimension(0, 280));
            calCard.setMinimumSize(new Dimension(0, 280));
            calCard.add(new ModernCalendar(), BorderLayout.CENTER);

            rc.gridy = 1;
            rc.weighty = 0.0;
            rc.insets = new Insets(0, 0, 0, 0);
            rightCol.add(calCard, rc);

            gbc.gridx = 1;
            gbc.weightx = 0.32;
            gbc.fill = GridBagConstraints.BOTH;
            gbc.insets = new Insets(0, 0, 0, 0);
            centerGrid.add(rightCol, gbc);

            contentPanel.add(centerGrid, BorderLayout.CENTER);
            mainLayout.add(sidebar, BorderLayout.WEST);
            mainLayout.add(contentPanel, BorderLayout.CENTER);
            setContentPane(mainLayout);
        }

        private void addSidebarBtn(JPanel p, String text, boolean active, java.awt.event.ActionListener act) {
            SidebarItem btn = new SidebarItem(text, active);
            btn.addActionListener(act);
            btn.addActionListener(e -> { for(SidebarItem b: sidebarButtons) b.setActive(b==btn); });
            sidebarButtons.add(btn);
            p.add(btn); p.add(Box.createRigidArea(new Dimension(0, 10)));
        }

        private JButton createSimpleLinkBtn(String text) {
            JButton b = new JButton(text);
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            b.setForeground(new Color(160, 200, 180));
            b.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false);
            b.setCursor(new Cursor(Cursor.HAND_CURSOR));
            b.setHorizontalAlignment(SwingConstants.LEFT);
            return b;
        }

        private void closeAndSwitch() {
            OfflineTutorApp mainApp = (OfflineTutorApp) getOwner();
            if(mainApp != null) {
                mainApp.syncThemeBackgrounds(); // Fixed syncing before switching UI panels
                if(isChatMode) mainApp.switchToChatMode();
                else if(isAudioMode) mainApp.switchToAudioMode();
                else mainApp.switchToQuizMode();
                mainApp.setLocationRelativeTo(null); mainApp.setVisible(true);
            }
            this.dispose();
        }

        private void startDisplayTimer() {
            new javax.swing.Timer(2000, e -> {
                if (displayStep++ % 2 == 0) dynamicDisplayLabel.setText(new java.text.SimpleDateFormat("hh:mm a").format(new java.util.Date()));
                else dynamicDisplayLabel.setText(new java.text.SimpleDateFormat("dd MMM").format(new java.util.Date()));
            }).start();
            dynamicDisplayLabel.setText(new java.text.SimpleDateFormat("hh:mm a").format(new java.util.Date()));
        }

        private class SidebarItem extends JButton {
            private boolean isActive;
            public SidebarItem(String text, boolean active) {
                super(text); this.isActive=active;
                setHorizontalAlignment(SwingConstants.LEFT);
                setFocusPainted(false); setBorderPainted(false); setContentAreaFilled(false);
                setCursor(new Cursor(Cursor.HAND_CURSOR));
                setBorder(BorderFactory.createEmptyBorder(12, 25, 12, 25));
                setMaximumSize(new Dimension(240, 50));
                updateLook();
            }
            public void setActive(boolean a) { isActive=a; updateLook(); repaint(); }
            private void updateLook() {
                boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                if (isActive) {
                    setForeground(Color.WHITE);
                } else {
                    setForeground(isDark ? new Color(160, 200, 180) : new Color(200, 220, 255));
                }
                setFont(new Font("Segoe UI", isActive ? Font.BOLD : Font.PLAIN, 14));
            }

        }

        private class GlassCardPanel extends JPanel {
            public GlassCardPanel() { setOpaque(false); setBorder(BorderFactory.createEmptyBorder(15,15,15,15)); }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                g2.setColor(isDark ? new Color(35, 35, 35) : new Color(255, 255, 255));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
                g2.setColor(isDark ? new Color(60, 60, 60) : new Color(230, 230, 235));
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 20, 20);
                g2.dispose();
                super.paintComponent(g);
            }
        }

        class ModernCalendar extends JPanel {
            private java.util.Calendar currentDisplayDate;
            private JLabel monthLabel;
            private JPanel gridPanel;
            private int selectedDay = -1;
            private final Color ACCENT_COLOR = new Color(0, 220, 255);

            public ModernCalendar() {
                currentDisplayDate = java.util.Calendar.getInstance();
                selectedDay = currentDisplayDate.get(java.util.Calendar.DAY_OF_MONTH);
                setLayout(new BorderLayout(0, 10)); setOpaque(false);
                setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

                JPanel header = new JPanel(new BorderLayout()); header.setOpaque(false);
                monthLabel = new JLabel("", SwingConstants.CENTER) {
                    protected void paintComponent(Graphics g) {
                        boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                        setForeground(isDark ? Color.WHITE : Color.BLACK);
                        super.paintComponent(g);
                    }
                };
                monthLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
                monthLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
                monthLabel.addMouseListener(new java.awt.event.MouseAdapter() {
                    public void mouseClicked(java.awt.event.MouseEvent e) { showDateSelectionDialog(); }
                });
                header.add(createNavButton("<", -1), BorderLayout.WEST);
                header.add(monthLabel, BorderLayout.CENTER);
                header.add(createNavButton(">", 1), BorderLayout.EAST);
                add(header, BorderLayout.NORTH);

                gridPanel = new JPanel(new GridLayout(0, 7, 3, 3)); gridPanel.setOpaque(false);
                add(gridPanel, BorderLayout.CENTER);
                refreshCalendar();
            }

            private JButton createNavButton(String text, int offset) {
                JButton b = new JButton(text); b.setContentAreaFilled(false); b.setBorderPainted(false);
                b.setForeground(Color.GRAY); b.setFont(new Font("Segoe UI", Font.BOLD, 16));
                b.addActionListener(e -> { currentDisplayDate.add(java.util.Calendar.MONTH, offset); refreshCalendar(); });
                return b;
            }

            private void showDateSelectionDialog() {
                JPanel p = new JPanel(new GridLayout(1, 2));
                String[] ms = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
                JComboBox<String> mb = new JComboBox<>(ms);
                mb.setSelectedIndex(currentDisplayDate.get(java.util.Calendar.MONTH));
                JSpinner ys = new JSpinner(new SpinnerNumberModel(currentDisplayDate.get(java.util.Calendar.YEAR), 1900, 2100, 1));
                p.add(mb); p.add(ys);
                if (JOptionPane.showConfirmDialog(this, p, "Jump to", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    currentDisplayDate.set(java.util.Calendar.MONTH, mb.getSelectedIndex());
                    currentDisplayDate.set(java.util.Calendar.YEAR, (Integer) ys.getValue());
                    refreshCalendar();
                }
            }

            private void refreshCalendar() {
                gridPanel.removeAll();
                java.util.Calendar cal = (java.util.Calendar) currentDisplayDate.clone();
                cal.set(java.util.Calendar.DAY_OF_MONTH, 1);
                monthLabel.setText(new java.text.SimpleDateFormat("MMM yyyy").format(cal.getTime()));

                String[] days = {"S", "M", "T", "W", "T", "F", "S"};
                for (String d : days) {
                    JLabel l = new JLabel(d, SwingConstants.CENTER);
                    l.setForeground(Color.GRAY); l.setFont(new Font("Segoe UI", Font.BOLD, 10));
                    gridPanel.add(l);
                }
                for (int i = 0; i < cal.get(java.util.Calendar.DAY_OF_WEEK) - 1; i++) gridPanel.add(new JLabel(""));

                int tDay = -1;
                java.util.Calendar now = java.util.Calendar.getInstance();
                if (now.get(java.util.Calendar.MONTH) == cal.get(java.util.Calendar.MONTH) && now.get(java.util.Calendar.YEAR) == cal.get(java.util.Calendar.YEAR)) tDay = now.get(java.util.Calendar.DAY_OF_MONTH);
                final int today = tDay;

                for (int i = 1; i <= cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH); i++) {
                    final int d = i;
                    JLabel cell = new JLabel(String.valueOf(i), SwingConstants.CENTER) {
                        protected void paintComponent(Graphics g) {
                            boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                            if (d == selectedDay) {
                                g.setColor(ACCENT_COLOR);
                                g.fillOval(getWidth()/2-10, getHeight()/2-10, 20, 20);
                                setForeground(Color.BLACK);
                            }
                            else if (d == today) {
                                g.setColor(ACCENT_COLOR);
                                g.drawOval(getWidth()/2-10, getHeight()/2-10, 19, 19);
                                setForeground(ACCENT_COLOR);
                            }
                            else {
                                setForeground(isDark ? Color.WHITE : Color.BLACK);
                            }
                            super.paintComponent(g);
                        }
                    };
                    cell.setCursor(new Cursor(Cursor.HAND_CURSOR));
                    cell.addMouseListener(new java.awt.event.MouseAdapter() { public void mouseClicked(java.awt.event.MouseEvent e) { selectedDay = d; refreshCalendar(); } });
                    gridPanel.add(cell);
                }
                gridPanel.revalidate(); gridPanel.repaint();
            }
        }

        private class DailyLineGraphPanel extends JPanel {
            private java.util.List<Float> sampleScores;
            public DailyLineGraphPanel() {
                setOpaque(false);
                setPreferredSize(new Dimension(400, 220));
                sampleScores = java.util.Arrays.asList(0.45f, 0.55f, 0.62f, 0.58f, 0.70f, 0.78f);
            }
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (sampleScores == null || sampleScores.size() < 2) return;
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int mL = 50, mB = 35, mR = 20, mT = 20;
                int w = getWidth(), h = getHeight();
                int gW = w - mL - mR, gH = h - mT - mB;

                g2.setColor(new Color(255, 255, 255, 80));
                g2.drawLine(mL, mT, mL, mT + gH);
                g2.drawLine(mL, mT + gH, mL + gW, mT + gH);

                double xScale = (double) gW / (sampleScores.size() - 1);
                java.util.List<Point> points = new java.util.ArrayList<>();
                for (int i = 0; i < sampleScores.size(); i++) {
                    float score = sampleScores.get(i);
                    int x = (int) (mL + i * xScale);
                    int y = (int) (mT + gH - score * gH);
                    points.add(new Point(x, y));
                }

                Path2D path = new Path2D.Double();
                path.moveTo(points.get(0).x, mT + gH);
                for (Point p : points) path.lineTo(p.x, p.y);
                path.lineTo(points.get(points.size() - 1).x, mT + gH);
                path.closePath();

                Color ac = new Color(0, 220, 255);
                GradientPaint gp = new GradientPaint(0, mT, new Color(ac.getRed(), ac.getGreen(), ac.getBlue(), 80), 0, mT + gH, new Color(ac.getRed(), ac.getGreen(), ac.getBlue(), 0));
                g2.setPaint(gp); g2.fill(path);

                g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.setColor(ac);
                for (int i = 0; i < points.size() - 1; i++) {
                    Point p1 = points.get(i), p2 = points.get(i + 1);
                    g2.drawLine(p1.x, p1.y, p2.x, p2.y);
                }

                g2.setStroke(new BasicStroke(1.5f));
                for (Point p : points) {
                    g2.setColor(Color.WHITE); g2.fillOval(p.x - 4, p.y - 4, 8, 8);
                    g2.setColor(ac); g2.drawOval(p.x - 4, p.y - 4, 8, 8);
                }
                g2.dispose();
            }
        }
    }

    private void playNotificationBell() {
        new Thread(() -> {
            try {
                File bellPath = new File("assets/notification_bell.wav");
                if (bellPath.exists()) {
                    AudioInputStream audioInput = AudioSystem.getAudioInputStream(bellPath);
                    Clip bellClip = AudioSystem.getClip();
                    bellClip.open(audioInput);
                    bellClip.start();
                }
            } catch (Exception ex) {
                System.out.println("Audio Error: " + ex.getMessage());
            }
        }).start();
    }

    private void triggerRestModeInternal(int restMins) {
        focusPanel.removeAll();
        BackgroundPanel restBG = new BackgroundPanel("assets/rest_bg.jpg");
        restBG.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();

        JLabel restLabel = new JLabel("TIME TO RECHARGE");
        restLabel.setFont(new Font("Segoe UI Black", Font.BOLD, 32));
        restLabel.setForeground(new Color(46, 204, 113));

        CircularTimer restTimer = new CircularTimer();
        restTimer.setSeconds(restMins * 60);
        restTimer.setRunning(true);

        javax.swing.Timer breakManager = new javax.swing.Timer(1000, e -> {
            if (restTimer.getSeconds() > 0) {
                restTimer.setSeconds(restTimer.getSeconds() - 1);
            } else {
                ((javax.swing.Timer)e.getSource()).stop();
                switchToFocusMode();
            }
        });

        gbc.gridy = 0; gbc.insets = new Insets(0, 0, 20, 0);
        restBG.add(restLabel, gbc);
        gbc.gridy = 1;
        restBG.add(restTimer, gbc);

        focusPanel.add(restBG, BorderLayout.CENTER);
        focusPanel.revalidate();
        focusPanel.repaint();
        breakManager.start();
    }

    private Map<String, Color[]> getThemes() {
        Map<String, Color[]> themes = new HashMap<>();
        themes.put("Spider-Verse Red", new Color[]{new Color(231, 76, 60), new Color(255, 45, 85)});
        themes.put("Deep Sea Blue", new Color[]{new Color(0, 220, 255), new Color(52, 152, 219)});
        themes.put("Emerald Forest", new Color[]{new Color(50, 255, 120), new Color(46, 204, 113)});
        return themes;
    }

    private JButton createTechniqueButton(String title, String subtitle, Color theme) {
        String subColor = isDarkMode() ? "#BBBBBB" : "#444444";
        JButton btn = new JButton("<html><center><b>" + title + "</b><br>" +
                "<font size='3' color='" + subColor + "'>" + subtitle + "</font></center></html>"){
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean isDark = isDarkMode();
                if (getModel().isRollover()) {
                    g2.setColor(theme);
                } else {
                    g2.setColor(isDark ? new Color(255, 255, 255, 20) : new Color(0, 0, 0, 20));
                }
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
                super.paintComponent(g);
                g2.dispose();
            }
        };
        btn.setFont(new Font("Segoe UI", Font.PLAIN, 18));
        btn.setForeground(isDarkMode() ? Color.WHITE : Color.BLACK);
        btn.setPreferredSize(new Dimension(280, 100));
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private void openSettings() {
        JPanel panel = new JPanel(new GridLayout(0, 1, 15, 15));
        panel.setBackground(new Color(40, 40, 40));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        JLabel label = new JLabel("SELECT GLOBAL THEME");
        label.setForeground(Color.WHITE);
        label.setFont(new Font("Segoe UI Bold", Font.PLAIN, 14));

        Map<String, Color[]> themes = getThemes();
        JComboBox<String> themeBox = new JComboBox<>(themes.keySet().toArray(new String[0]));

        themeBox.addActionListener(e -> {
            String selected = (String) themeBox.getSelectedItem();
            currentAccentColor = themes.get(selected)[0];
            SwingUtilities.updateComponentTreeUI(this);
            this.repaint();
        });

        panel.add(label);
        panel.add(themeBox);
        JOptionPane.showMessageDialog(this, panel, "Settings", JOptionPane.PLAIN_MESSAGE);
    }

    private static class TutorTranslator implements Translator<float[], Float> {
        private final int FIXED_SEQUENCE_LENGTH = 10;
        @Override
        public NDList processInput(TranslatorContext ctx, float[] input) {
            NDManager manager = ctx.getNDManager();
            float[] paddedInput = new float[FIXED_SEQUENCE_LENGTH];
            Arrays.fill(paddedInput, 0.5f);
            int startIdx = Math.max(0, input.length - FIXED_SEQUENCE_LENGTH);
            int fillCount = Math.min(input.length, FIXED_SEQUENCE_LENGTH);
            System.arraycopy(input, startIdx, paddedInput, FIXED_SEQUENCE_LENGTH - fillCount, fillCount);
            return new NDList(manager.create(paddedInput).reshape(1, FIXED_SEQUENCE_LENGTH, 1));
        }
        @Override
        public Float processOutput(TranslatorContext ctx, NDList list) {
            return list.singletonOrThrow().getFloat();
        }
    }

    private void setAppIcon() {
        try {
            File iconFile = new File("logo.png");
            if (iconFile.exists()) {
                BufferedImage img = ImageIO.read(iconFile);
                this.setIconImage(img);
            } else {
                System.out.println("Taskbar icon not found at: " + iconFile.getAbsolutePath());
            }
        } catch (Exception e) {
            System.err.println("Could not load app icon: " + e.getMessage());
        }
    }

    private void resetButtonStyles() {
        QuizOptionButton[] buttons = {btnA, btnB, btnC, btnD};
        for (QuizOptionButton btn : buttons) {
            btn.resetVisual();
        }
    }

    public static void main(String[] args) {
        com.formdev.flatlaf.FlatDarkLaf.setup();
        SwingUtilities.invokeLater(() -> new OfflineTutorApp());
    }

    private class VoiceAssistant {
        private com.sun.speech.freetts.Voice voice;
        public VoiceAssistant() {
            System.setProperty("freetts.voices", "com.sun.speech.freetts.en.us.cmu_us_kal.KevinVoiceDirectory");
            this.voice = com.sun.speech.freetts.VoiceManager.getInstance().getVoice("kevin16");
            if (this.voice != null) {
                this.voice.allocate();
                this.voice.setRate(130.0f);
                this.voice.setPitch(110.0f);
            } else {
                System.err.println("Error: Kevin16 voice not found in classpath.");
            }
        }
        public void setRate(float rate) {
            if (voice != null) voice.setRate(rate);
        }
        public void setPitch(float pitch) {
            if (voice != null) voice.setPitch(pitch);
        }
        public void speak(String text) {
            if (voice == null || text == null) return;
            if (!isSpeechEnabled) {
                voice.getAudioPlayer().cancel();
                return;
            }
            new Thread(() -> {
                try {
                    voice.getAudioPlayer().cancel();
                    voice.speak(text);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }).start();
        }
    }

    class FlashcardDeckDialog extends JDialog {
        private int currentIndex = 0;
        private boolean isFlipped = false;

        public FlashcardDeckDialog(Frame owner, String[][] cards) {
            super(owner, "PaLO Flashcard Study", true);
            setSize(700, 450);
            setLocationRelativeTo(owner);
            boolean isDark = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
            getContentPane().setBackground(isDark ? new Color(18, 18, 18) : Color.WHITE);
            setLayout(new BorderLayout());

            JPanel cardContainer = new JPanel(new CardLayout());
            cardContainer.setOpaque(false);
            cardContainer.setBorder(BorderFactory.createEmptyBorder(30, 50, 30, 50));

            JLabel contentLabel = new JLabel("", SwingConstants.CENTER);
            contentLabel.setFont(new Font("Segoe UI Semibold", Font.PLAIN, 28));

            JPanel mainCard = new JPanel(new BorderLayout()) {
                @Override
                protected void paintComponent(Graphics g) {
                    boolean isDarkScope = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    if (isDarkScope) {
                        g2.setColor(isFlipped ? new Color(30, 40, 50) : new Color(45, 45, 45));
                    } else {
                        g2.setColor(isFlipped ? new Color(220, 240, 255) : new Color(240, 240, 240));
                    }
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), 30, 30);
                    g2.setColor(isFlipped ? new Color(0, 220, 255) : (isDarkScope ? new Color(100, 100, 100) : new Color(180, 180, 180)));
                    g2.setStroke(new BasicStroke(3));
                    g2.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 30, 30);
                    g2.dispose();
                }
            };
            mainCard.setOpaque(false);
            mainCard.add(contentLabel, BorderLayout.CENTER);
            mainCard.setCursor(new Cursor(Cursor.HAND_CURSOR));

            Runnable updateUI = () -> {
                boolean isDarkScope = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                isFlipped = false;
                contentLabel.setText("<html><center>" + cards[currentIndex][0] + "</center></html>");
                contentLabel.setForeground(isDarkScope ? Color.WHITE : Color.BLACK);
                mainCard.repaint();
            };

            mainCard.addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    boolean isDarkScope = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    isFlipped = !isFlipped;
                    if (isFlipped) {
                        contentLabel.setText("<html><center style='padding:20px;'>" + cards[currentIndex][1] + "</center></html>");
                        contentLabel.setForeground(isDarkScope ? new Color(0, 220, 255) : new Color(0, 150, 200));
                    } else {
                        contentLabel.setText("<html><center>" + cards[currentIndex][0] + "</center></html>");
                        contentLabel.setForeground(isDarkScope ? Color.WHITE : Color.BLACK);
                    }
                    mainCard.repaint();
                }
            });

            JButton btnPrev = createNavArrow("«");
            JButton btnNext = createNavArrow("»");

            btnPrev.addActionListener(e -> {
                if (currentIndex > 0) { currentIndex--; updateUI.run(); }
            });
            btnNext.addActionListener(e -> {
                if (currentIndex < cards.length - 1) { currentIndex++; updateUI.run(); }
            });

            JPanel centerPanel = new JPanel(new BorderLayout(20, 0));
            centerPanel.setOpaque(false);
            centerPanel.add(btnPrev, BorderLayout.WEST);
            centerPanel.add(mainCard, BorderLayout.CENTER);
            centerPanel.add(btnNext, BorderLayout.EAST);

            JLabel hint = new JLabel("Click the card to reveal the answer", SwingConstants.CENTER);
            hint.setForeground(Color.GRAY);
            hint.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));

            add(centerPanel, BorderLayout.CENTER);
            add(hint, BorderLayout.SOUTH);
            updateUI.run();
        }

        private JButton createNavArrow(String arrow) {
            JButton b = new JButton(arrow);
            b.setFont(new Font("Segoe UI", Font.BOLD, 40));
            b.setForeground(new Color(100, 100, 100));
            b.setContentAreaFilled(false);
            b.setBorderPainted(false);
            b.setFocusPainted(false);
            b.setCursor(new Cursor(Cursor.HAND_CURSOR));
            b.addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) {
                    boolean isDarkScope = UIManager.getLookAndFeel().getClass().getName().contains("Dark");
                    b.setForeground(isDarkScope ? Color.WHITE : Color.BLACK);
                }
                public void mouseExited(MouseEvent e) {
                    b.setForeground(new Color(100, 100, 100));
                }
            });
            return b;
        }
    }

    public void startFlashcardWorkflow() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select Textbook for Flashcards");
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File selectedFile = chooser.getSelectedFile();
        JDialog progress = new JDialog(this, "PaLO - Thinking", true);
        progress.add(new JLabel("AI is extracting concepts and creating cards...", SwingConstants.CENTER));
        progress.setSize(400, 100);
        progress.setLocationRelativeTo(this);

        new Thread(() -> {
            try {
                String text = processPDF(selectedFile);
                if (text.length() > 4000) text = text.substring(0, 4000);

                String prompt = "Extract 10 key concepts from this text and turn them into Flashcards. " +
                        "Format: Front is a question/term, Back is a concise 1-sentence explanation. " +
                        "Return JSON array ONLY: [{\"front\":\"...\", \"back\":\"...\"}]";

                String raw = llamaConnection.generateMCQs(text, prompt, 10);
                String json = cleanAiJsonResponse(raw);
                JsonArray arr = JsonParser.parseString(json).getAsJsonArray();

                String[][] cards = new String[arr.size()][2];
                for (int i = 0; i < arr.size(); i++) {
                    cards[i][0] = arr.get(i).getAsJsonObject().get("front").getAsString();
                    cards[i][1] = arr.get(i).getAsJsonObject().get("back").getAsString();
                }

                SwingUtilities.invokeLater(() -> {
                    progress.dispose();
                    new FlashcardDeckDialog((Frame)getOwner(), cards).setVisible(true);
                });

            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    progress.dispose();
                    JOptionPane.showMessageDialog(this, "AI Error: " + ex.getMessage());
                });
            }
        }).start();

        progress.setVisible(true);
    }
}