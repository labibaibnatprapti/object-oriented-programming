import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.swing.*;

public class UserAuth extends JFrame {

    private static final Path USERS_FILE = Paths.get("users.txt");
    private static final SecureRandom RANDOM = new SecureRandom();

    // Each record contains: phone, password hash, salt, verified flag.
    private final Map<String, String[]> users = new HashMap<>();

    private final CardLayout cards = new CardLayout();
    private final JPanel mainPanel = new JPanel(cards);

    private final JTextField loginEmail = new JTextField(20);
    private final JPasswordField loginPassword = new JPasswordField(20);

    private final JTextField registerEmail = new JTextField(20);
    private final JTextField registerPhone = new JTextField(20);
    private final JPasswordField registerPassword = new JPasswordField(20);
    private final JPasswordField registerConfirm = new JPasswordField(20);

    private final JTextField forgotEmail = new JTextField(20);
    private final JTextField forgotPhone = new JTextField(20);

    private final JTextField codeField = new JTextField(20);
    private final JPasswordField resetPasswordField = new JPasswordField(20);
    private final JPasswordField resetConfirmField = new JPasswordField(20);

    private String otp;
    private String resetEmail;
    private int attempts;
    private long otpExpiresAt;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UserAuth window = new UserAuth();
            window.setVisible(true);
        });
    }

    public UserAuth() {
        setTitle("Weather Forecast & Alert System");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        mainPanel.add(page(
                "Welcome",
                new String[]{},
                new JComponent[]{},
                new String[]{"Login", "Register", "Exit"},
                new String[]{"login", "register", "exit"}
        ), "menu");

        mainPanel.add(page(
                "Login",
                new String[]{"Gmail:", "Password:"},
                new JComponent[]{loginEmail, loginPassword},
                new String[]{"Login", "Forgot Password", "Back"},
                new String[]{"doLogin", "forgot", "menu"}
        ), "login");

        mainPanel.add(page(
                "Register",
                new String[]{"Gmail:", "Phone:", "Password:", "Confirm:"},
                new JComponent[]{
                    registerEmail, registerPhone,
                    registerPassword, registerConfirm
                },
                new String[]{"Register", "Back"},
                new String[]{"doRegister", "menu"}
        ), "register");

        mainPanel.add(page(
                "Forgot Password",
                new String[]{"Gmail:", "Phone:"},
                new JComponent[]{forgotEmail, forgotPhone},
                new String[]{"Send Code", "Back"},
                new String[]{"sendCode", "menu"}
        ), "forgot");

        mainPanel.add(page(
                "Reset Password",
                new String[]{"OTP Code:", "New Password:", "Confirm:"},
                new JComponent[]{
                    codeField, resetPasswordField, resetConfirmField
                },
                new String[]{"Reset", "Back"},
                new String[]{"resetPassword", "menu"}
        ), "reset");

        add(mainPanel);
        setSize(500, 320);
        setLocationRelativeTo(null);
        cards.show(mainPanel, "menu");

        load();
    }

    private JPanel page(
            String title,
            String[] labels,
            JComponent[] inputs,
            String[] buttonNames,
            String[] actions) {

        JPanel panel = new JPanel(new BorderLayout(10, 15));
        panel.setBorder(
                BorderFactory.createEmptyBorder(15, 15, 15, 15)
        );

        panel.add(
                new JLabel(title, SwingConstants.CENTER),
                BorderLayout.NORTH
        );

        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));

        for (int i = 0; i < labels.length; i++) {
            fields.add(new JLabel(labels[i]));
            fields.add(inputs[i]);
        }

        JPanel buttons = new JPanel(new FlowLayout());

        for (int i = 0; i < buttonNames.length; i++) {
            JButton button = new JButton(buttonNames[i]);

            // Capture the action, not the changing loop index.
            final String action = actions[i];
            button.addActionListener(e -> handleAction(action));

            buttons.add(button);
        }

        panel.add(fields, BorderLayout.CENTER);
        panel.add(buttons, BorderLayout.SOUTH);
        return panel;
    }

    private void handleAction(String action) {
        try {
            switch (action) {
                case "login":
                case "register":
                case "forgot":
                case "menu":
                    clearResetSession();
                    cards.show(mainPanel, action);
                    break;
                case "doLogin":
                    doLogin();
                    break;
                case "doRegister":
                    doRegister();
                    break;
                case "sendCode":
                    sendCode();
                    break;
                case "resetPassword":
                    resetPassword();
                    break;
                case "exit":
                    System.exit(0);
                    break;
                default:
                    throw new IllegalArgumentException(
                            "Unknown action: " + action
                    );
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            msg("Operation failed: " + ex.getMessage());
        }
    }

    private String normalizeEmail(JTextField field) {
        return field.getText().trim().toLowerCase(Locale.ROOT);
    }

    private void doLogin() {
        String email = normalizeEmail(loginEmail);
        String password = new String(loginPassword.getPassword());
        String[] user = users.get(email);

        if (user == null
                || !hash(password, user[2]).equals(user[1])) {
            msg("Incorrect email or password.");
            return;
        }

        loginPassword.setText("");
        dashboard(email, Boolean.parseBoolean(user[3]));
    }

    private void doRegister() throws IOException {
        String email = normalizeEmail(registerEmail);
        String phone = registerPhone.getText().trim();
        String password = new String(registerPassword.getPassword());
        String confirm = new String(registerConfirm.getPassword());

        if (!email.matches("[a-z0-9._%+-]+@gmail\\.com")) {
            msg("Enter a valid Gmail address.");
            return;
        }

        if (users.containsKey(email)) {
            msg("Account already exists.");
            return;
        }

        if (!phone.matches("\\+8801[3-9]\\d{8}")) {
            msg("Enter a phone number such as +8801712345678.");
            return;
        }

        if (!validPassword(password, confirm)) {
            return;
        }

        String salt = salt();
        users.put(email, new String[]{
            phone, hash(password, salt), salt, "false"
        });

        try {
            save();
        } catch (IOException ex) {
            users.remove(email);
            throw ex;
        }

        registerPassword.setText("");
        registerConfirm.setText("");

        msg("Registration successful.");
        dashboard(email, false);
    }

    private void sendCode() {
        String email = normalizeEmail(forgotEmail);
        String phone = forgotPhone.getText().trim();
        String[] user = users.get(email);

        clearResetSession();

        if (user == null || !user[0].equals(phone)) {
            msg("Email or phone does not match.");
            return;
        }

        resetEmail = email;
        otp = String.format(
                Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000)
        );
        attempts = 3;
        otpExpiresAt = System.currentTimeMillis() + 5 * 60 * 1000L;

        msg("Demo only — no email or SMS was sent.\n"
                + "OTP: " + otp + "\nValid for 5 minutes.");

        cards.show(mainPanel, "reset");
    }

    private void resetPassword() throws IOException {
        if (otp == null || resetEmail == null || attempts <= 0) {
            msg("Request a new reset code first.");
            cards.show(mainPanel, "forgot");
            return;
        }

        if (System.currentTimeMillis() >= otpExpiresAt) {
            clearResetSession();
            msg("Code expired. Request a new code.");
            cards.show(mainPanel, "forgot");
            return;
        }

        if (!otp.equals(codeField.getText().trim())) {
            attempts--;

            if (attempts <= 0) {
                clearResetSession();
                msg("Too many wrong attempts. Request a new code.");
                cards.show(mainPanel, "forgot");
            } else {
                msg("Wrong code. Attempts left: " + attempts);
            }
            return;
        }

        String password = new String(resetPasswordField.getPassword());
        String confirm = new String(resetConfirmField.getPassword());

        if (!validPassword(password, confirm)) {
            return;
        }

        String email = resetEmail;
        String[] previous = users.get(email);

        if (previous == null) {
            clearResetSession();
            msg("Account no longer exists.");
            cards.show(mainPanel, "menu");
            return;
        }

        String salt = salt();

        // A password reset does not independently verify the account.
        users.put(email, new String[]{
            previous[0], hash(password, salt), salt, previous[3]
        });

        try {
            save();
        } catch (IOException ex) {
            users.put(email, previous);
            throw ex;
        }

        clearResetSession();
        msg("Password reset successful. Please log in.");
        loginEmail.setText(email);
        loginPassword.setText("");
        cards.show(mainPanel, "login");
    }

    private boolean validPassword(String password, String confirm) {
        if (password.length() < 8) {
            msg("Password must contain at least 8 characters.");
            return false;
        }

        if (!password.equals(confirm)) {
            msg("Passwords do not match.");
            return false;
        }

        return true;
    }

    private void clearResetSession() {
        otp = null;
        resetEmail = null;
        attempts = 0;
        otpExpiresAt = 0;

        codeField.setText("");
        resetPasswordField.setText("");
        resetConfirmField.setText("");
    }

    private void dashboard(String email, boolean verified) {
        MainDashboard dashboard = new MainDashboard(email, verified);
        dashboard.setVisible(true);
        dispose();
    }

    private void msg(String text) {
        JOptionPane.showMessageDialog(this, text);
    }

    private static String salt() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static String hash(String password, String salt) {
        PBEKeySpec spec = new PBEKeySpec(
                password.toCharArray(),
                Base64.getDecoder().decode(salt),
                10000,
                256
        );

        try {
            byte[] key = SecretKeyFactory
                    .getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();

            return Base64.getEncoder().encodeToString(key);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(
                    "Password hashing failed.", ex
            );
        } finally {
            spec.clearPassword();
        }
    }

    private void load() {
        if (!Files.exists(USERS_FILE)) {
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(
                USERS_FILE, StandardCharsets.UTF_8)) {

            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", -1);

                if (parts.length != 5) {
                    continue;
                }

                users.put(parts[0], new String[]{
                    parts[1], parts[2], parts[3], parts[4]
                });
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(
                    "Could not load users.txt; startup stopped.", ex
            );
        }
    }

    private void save() throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(
                USERS_FILE, StandardCharsets.UTF_8)) {

            for (Map.Entry<String, String[]> entry : users.entrySet()) {
                writer.write(
                        entry.getKey() + ","
                        + String.join(",", entry.getValue())
                );
                writer.newLine();
            }
        }
    }
}
