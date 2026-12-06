package lostfound.ui;

import javax.swing.*;
import java.awt.FlowLayout;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;

final class EventDatePanel extends JPanel {
    private final JComboBox<Integer> year = new JComboBox<>();
    private final JComboBox<Integer> month = new JComboBox<>();
    private final JComboBox<Integer> day = new JComboBox<>();

    EventDatePanel() {
        super(new FlowLayout(FlowLayout.LEFT, 8, 0));
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        for (int value = 1900; value <= today.getYear() + 10; value++) year.addItem(value);
        for (int value = 1; value <= 12; value++) month.addItem(value);
        year.setEditable(false);
        month.setEditable(false);
        day.setEditable(false);
        year.setSelectedItem(today.getYear());
        month.setSelectedItem(today.getMonthValue());
        updateDays();
        day.setSelectedItem(today.getDayOfMonth());
        add(new JLabel("Year")); add(year);
        add(new JLabel("Month")); add(month);
        add(new JLabel("Day")); add(day);
        year.addActionListener(e -> updateDays());
        month.addActionListener(e -> updateDays());
    }

    private void updateDays() {
        Integer selectedDay = (Integer) day.getSelectedItem();
        int count = YearMonth.of((Integer) year.getSelectedItem(),
                (Integer) month.getSelectedItem()).lengthOfMonth();
        day.removeAllItems();
        for (int value = 1; value <= count; value++) day.addItem(value);
        if (selectedDay != null) day.setSelectedItem(Math.min(selectedDay, count));
    }

    LocalDateTime selectedDateTime() {
        return LocalDate.of((Integer) year.getSelectedItem(), (Integer) month.getSelectedItem(),
                (Integer) day.getSelectedItem()).atStartOfDay();
    }
}
