package com.proctor.ui;

import com.proctor.risk.RiskLevel;
import com.proctor.risk.RiskResult;
import com.proctor.rules.EventType;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;

/** Side panel: the live risk level, event counts, and a scrolling log of events. All methods are thread-safe. */
public class SessionPanel extends JPanel {

    private static final Color GREEN = new Color(0, 140, 60);
    private static final Color ORANGE = new Color(220, 130, 0);
    private static final Color RED = new Color(200, 30, 30);

    private final JLabel riskLabel = new JLabel("Risk: LOW (0.0)");
    private final JLabel countsLabel = new JLabel();
    private final JTextArea log = new JTextArea();
    private final JButton recalibrateButton = new JButton("Recalibrate");

    public SessionPanel() {
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        setPreferredSize(new Dimension(300, 480));

        riskLabel.setFont(riskLabel.getFont().deriveFont(Font.BOLD, 20f));
        riskLabel.setForeground(GREEN);
        countsLabel.setText(countsHtml(0, 0, 0));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(riskLabel);
        top.add(countsLabel);
        top.add(recalibrateButton);
        add(top, BorderLayout.NORTH);

        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(log);
        scroll.setBorder(BorderFactory.createTitledBorder("Events"));
        add(scroll, BorderLayout.CENTER);
    }

    /** What happens when the user clicks Recalibrate. */
    public void setRecalibrateAction(Runnable action) {
        recalibrateButton.addActionListener(e -> action.run());
    }

    public void setRisk(RiskResult risk) {
        String text = risk.summaryLine();
        String counts = countsHtml(risk.countOf(EventType.NO_FACE),
                risk.countOf(EventType.MULTIPLE_FACES), risk.countOf(EventType.LOOKING_AWAY));
        Color color = colorFor(risk.level());
        SwingUtilities.invokeLater(() -> {
            riskLabel.setText(text);
            riskLabel.setForeground(color);
            countsLabel.setText(counts);
        });
    }

    public void appendLine(String line) {
        SwingUtilities.invokeLater(() -> {
            log.append(line + "\n");
            log.setCaretPosition(log.getDocument().getLength());
        });
    }

    static Color colorFor(RiskLevel level) {
        return switch (level) {
            case LOW -> GREEN;
            case MODERATE -> ORANGE;
            case HIGH -> RED;
        };
    }

    private static String countsHtml(int noFace, int multiple, int away) {
        return "<html>No face: " + noFace + "<br>Multiple faces: " + multiple
                + "<br>Looking away: " + away + "</html>";
    }
}
