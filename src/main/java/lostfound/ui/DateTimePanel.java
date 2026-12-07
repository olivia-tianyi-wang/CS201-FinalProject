package lostfound.ui;

import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerDateModel;
import java.awt.FlowLayout;
import java.text.ParseException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.TimeZone;

/** Edits a Beijing local date and time, independent of the computer's timezone. */
final class DateTimePanel extends JPanel {
    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
    private final JSpinner spinner;

    DateTimePanel(LocalDateTime initial) {
        super(new FlowLayout(FlowLayout.LEFT, 0, 0));
        // Swing's date model uses the older Date type (an instant).
        // Explicitly apply Beijing time when converting our LocalDateTime to that instant.
        Date date = Date.from(initial.atZone(BEIJING).toInstant());
        spinner = new JSpinner(new SpinnerDateModel(date, null, null, java.util.Calendar.MINUTE));
        JSpinner.DateEditor editor = new JSpinner.DateEditor(spinner, "yyyy-MM-dd HH:mm:ss");
        editor.getFormat().setTimeZone(TimeZone.getTimeZone(BEIJING));
        // Reject impossible dates rather than silently rolling them into the next month.
        editor.getFormat().setLenient(false);
        // Reformat the text after changing the timezone, before commitEdit parses it.
        editor.getTextField().setValue(date);
        spinner.setEditor(editor);
        add(spinner);
    }

    /** Parses any typed edit before converting the model value back to Beijing local time. */
    LocalDateTime selectedTime() {
        try {
            // Text typed into the editor may not yet be reflected in spinner.getValue().
            spinner.commitEdit();
        } catch (ParseException error) {
            throw new IllegalArgumentException("Enter a valid Beijing date and time.", error);
        }
        return ((Date) spinner.getValue()).toInstant().atZone(BEIJING).toLocalDateTime();
    }
}
