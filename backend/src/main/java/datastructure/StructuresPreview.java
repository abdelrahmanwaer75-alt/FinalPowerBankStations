package datastructure;

import datastructure.models.Station;
import datastructure.services.PowerBankService;

import javax.swing.*;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;

public final class StructuresPreview {
    // Creates a new StructuresPreview.
    private StructuresPreview() {}

    // Starts the application.
    public static void main(String[] args) {
        PowerBankService service = new PowerBankService();
        List<Station> stations = new ArrayList<>();
        for (Station station : service.getStationsSortedByAvailability()) stations.add(station);
        String report = StructuresReport.build(service.getPowerBanks(), stations,
                service.getStatusHistory(), service.getWaitingRequests());

        if (args.length > 0 && "--text".equals(args[0])) {
            System.out.println(report);
            return;
        }
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Structures view (demo data, no database)");
            JTextArea area = new JTextArea(report);
            area.setEditable(false);
            area.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
            frame.add(new JScrollPane(area), BorderLayout.CENTER);
            frame.setSize(900, 700);
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            frame.setVisible(true);
        });
    }
}
