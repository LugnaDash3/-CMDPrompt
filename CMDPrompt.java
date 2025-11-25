import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

public class CMDPrompt extends Frame {

    private final TextArea terminal;
    private final Font mono = new Font("Monospaced", Font.PLAIN, 14);

    private int promptPos = 0;
    private File currentDir = new File(System.getProperty("user.dir"));
    private final String userAtHost;
    private final List<String> history = new ArrayList<>();
    private int historyIndex = -1;

    private volatile Process runningProcess = null;
    private volatile Thread readerThread = null;

    public CMDPrompt() {
        super("CMD Prompt - Realistic AWT");

        
        String user = System.getProperty("user.name", "user");
        String host = "localhost";
        try {
            host = InetAddress.getLocalHost().getHostName();
        } catch (Exception ignored) {}
        userAtHost = user + "@" + host;

        setLayout(new BorderLayout());
        terminal = new TextArea();
        terminal.setFont(mono);
        terminal.setBackground(Color.BLACK);
        terminal.setForeground(Color.WHITE);
        terminal.setEditable(true);
        terminal.setCursor(new Cursor(Cursor.TEXT_CURSOR));
        add(terminal, BorderLayout.CENTER);

        
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exitClean();
            }
        });

        
        terminal.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int caret = terminal.getCaretPosition();

                
                if (caret < promptPos && e.getKeyCode() != KeyEvent.VK_LEFT &&
                    e.getKeyCode() != KeyEvent.VK_UP &&
                    e.getKeyCode() != KeyEvent.VK_RIGHT &&
                    e.getKeyCode() != KeyEvent.VK_DOWN) {
                    terminal.setCaretPosition(terminal.getText().length());
                }

                
                if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
                    if (terminal.getCaretPosition() <= promptPos) {
                        e.consume();
                    }
                }

                
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    e.consume();
                    String cmdLine = getCurrentInput();
                    appendText("\n");
                    executeCommand(cmdLine);
                }

                
                if (e.getKeyCode() == KeyEvent.VK_UP) {
                    e.consume();
                    browseHistory(-1);
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    e.consume();
                    browseHistory(+1);
                }

                
                if (e.isControlDown() && e.getKeyCode() == KeyEvent.VK_C) {
                    e.consume();
                    cancelRunningProcess();
                }
            }

            @Override
            public void keyTyped(KeyEvent e) 
                {
                if (terminal.getCaretPosition() < promptPos) {
                    terminal.setCaretPosition(terminal.getText().length());
                }
            }
        });

        appendText("CMD Prompt (AWT) - type 'help' for commands\n\n");
        printPrompt();

        setSize(900, 520);
        setLocationRelativeTo(null);
        setVisible(true);

        EventQueue.invokeLater(() -> terminal.requestFocus());
    }

    private void appendText(String s) {
        EventQueue.invokeLater(() -> {
            terminal.append(s);
            terminal.setCaretPosition(terminal.getText().length());
        });
    }

    private String getCurrentInput() {
        String all = terminal.getText();
        if (promptPos >= all.length()) return "";
        return all.substring(promptPos).replaceAll("\r", "");
    }

    private void replaceCurrentInput(String s) {
        EventQueue.invokeLater(() -> {
            String all = terminal.getText();
            terminal.replaceRange(s, promptPos, all.length());
            terminal.setCaretPosition(terminal.getText().length());
        });
    }

    private void printPrompt() {
        String prompt = String.format("%s:%s> ", userAtHost, currentDir.getPath());
        appendText(prompt);
        promptPos = terminal.getText().length();
    }

    private void executeCommand(String cmdLine) {
        String cmd = cmdLine.trim();
        if (!cmd.isEmpty()) {
            history.add(cmd);
        }
        historyIndex = -1;

        if (cmd.isEmpty()) {
            printPrompt();
            return;
        }

        String lower = cmd.toLowerCase();
        try {
            switch (lower) {
                case "help":
                    appendText(
                        "Built-in commands:\n" +
                        "  help           - show this message\n" +
                        "  clear | cls    - clear the screen\n" +
                        "  cd <dir>       - change directory\n" +
                        "  dir | ls       - list files\n" +
                        "  history        - show command history\n" +
                        "  exit           - close prompt\n" +
                        "External commands run via OS shell.\n\n"
                    );
                    printPrompt();
                    break;

                case "clear":
                case "cls":
                    terminal.setText("");   // clear screen
                    promptPos = 0;          // reset prompt
                    printPrompt();
                    break;

                case "exit":
                case "quit":
                    appendText("Exiting...\n");
                    exitClean();
                    break;

                case "history":
                    for (int i = 0; i < history.size(); i++) {
                        appendText(String.format("%4d  %s\n", i + 1, history.get(i)));
                    }
                    appendText("\n");
                    printPrompt();
                    break;

                default:
                    if (lower.startsWith("cd ")) {
                        String[] parts = cmd.split("\\s+", 2);
                        String target = parts.length > 1 ? parts[1].trim() : System.getProperty("user.home");
                        changeDirectory(target);
                        printPrompt();
                    } else if (lower.equals("cd")) {
                        changeDirectory(System.getProperty("user.home"));
                        printPrompt();
                    } else if (lower.equals("dir") || lower.equals("ls")) {
                        listDirectory();
                        printPrompt();
                    } else {
                        runExternalCommand(cmd);
                    }
            }
        } catch (Exception ex) {
            appendText("Error: " + ex.getMessage() + "\n");
            printPrompt();
        }
    }

    private void changeDirectory(String target) {
        File dest;
        if (target.equals("~")) {
            dest = new File(System.getProperty("user.home"));
        } else {
            dest = new File(target);
            if (!dest.isAbsolute()) dest = new File(currentDir, target);
        }
        if (!dest.exists() || !dest.isDirectory()) {
            appendText("cd: no such directory: " + target + "\n");
        } else {
            currentDir = dest;
        }
    }

    private void listDirectory() {
        File[] files = currentDir.listFiles();
        if (files == null) {
            appendText("Unable to list directory.\n");
        } else {
            for (File f : files) {
                String type = f.isDirectory() ? "<DIR>" : "     ";
                appendText(String.format("%-6s %10d  %s\n", type, f.isFile() ? f.length() : 0, f.getName()));
            }
            appendText("\n");
        }
    }

    private void browseHistory(int dir) {
        if (history.isEmpty()) return;
        if (historyIndex == -1) historyIndex = history.size();
        historyIndex += dir;
        if (historyIndex < 0) historyIndex = 0;
        if (historyIndex >= history.size()) {
            historyIndex = history.size();
            replaceCurrentInput("");
            return;
        }
        replaceCurrentInput(history.get(historyIndex));
    }

    private void runExternalCommand(String cmdLine) {
        appendText("[Running] " + cmdLine + "\n");
        String os = System.getProperty("os.name").toLowerCase();
        ProcessBuilder pb = os.contains("win") ?
                new ProcessBuilder("cmd.exe", "/c", cmdLine) :
                new ProcessBuilder("/bin/sh", "-c", cmdLine);

        pb.directory(currentDir);
        pb.redirectErrorStream(true);

        try {
            runningProcess = pb.start();

            readerThread = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(runningProcess.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) appendText(line + "\n");
                } catch (IOException ioe) {
                    appendText("IO error: " + ioe.getMessage() + "\n");
                }
            }, "cmd-reader");
            readerThread.start();

            Thread waiter = new Thread(() -> {
                try {
                    int code = runningProcess.waitFor();
                    appendText(String.format("[Process exited with code %d]\n\n", code));
                } catch (InterruptedException ignored) {}
                finally {
                    runningProcess = null;
                    readerThread = null;
                    printPrompt();
                }
            }, "cmd-waiter");
            waiter.start();
        } catch (IOException e) {
            appendText("Failed to execute: " + e.getMessage() + "\n");
            runningProcess = null;
            readerThread = null;
            printPrompt();
        }
    }

    private void cancelRunningProcess() {
        if (runningProcess != null) {
            appendText("^C\n");
            try { runningProcess.destroy(); } catch (Exception ignored) {}
            printPrompt();
        } else {
            appendText("^C\n");
            printPrompt();
        }
    }

    private void exitClean() {
        if (runningProcess != null) {
            try { runningProcess.destroyForcibly(); } catch (Exception ignored) {}
        }
        dispose();
        System.exit(0);
    }

    public static void main(String[] args) {
        EventQueue.invokeLater(CMDPrompt::new);
    }
}
