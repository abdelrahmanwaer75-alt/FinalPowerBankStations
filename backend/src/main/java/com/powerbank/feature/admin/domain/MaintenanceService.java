package com.powerbank.feature.admin.domain;

import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.station.data.PowerBankRepository;
import com.powerbank.feature.station.data.StationRepository;
import com.powerbank.feature.reservation.domain.WaitingListService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.powerbank.config.CrackMeasureSchema;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.maintenance.presentation.MaintenanceCreateRequest;
import com.powerbank.feature.maintenance.presentation.MaintenanceResponse;
import com.powerbank.feature.maintenance.presentation.MaintenanceUpdateRequest;
import com.powerbank.shared.web.PageResponse;

@Service
@Transactional
public class MaintenanceService {
    /**
     * The numbers a customer complaint measured, when the columns exist. Without
     * them the list still works: the same names come back as NULL.
     */
    private static final String CRACK_COLUMNS =
            "m.crack_percent,m.crack_regions,m.crack_largest_area_pct,m.crack_photos,m.analysis_width,m.crack_method";
    private static final String NO_CRACK_COLUMNS =
            "NULL crack_percent,NULL crack_regions,NULL crack_largest_area_pct,"
                    + "NULL crack_photos,NULL analysis_width,NULL crack_method";
    /** Open work first, then whatever the caller asked for. */
    private static final String STATUS_ORDER =
            "FIELD(m.status,'OPEN','ASSIGNED','IN_PROGRESS','COMPLETED','CANCELLED')";

    private final JdbcTemplate jdbc;
    private final AdminAccess access;
    private final StationRepository stations;
    private final PowerBankRepository banks;
    private final WaitingListService waitingList;
    public MaintenanceService(JdbcTemplate jdbc, AdminAccess access, StationRepository stations,
                              PowerBankRepository banks, WaitingListService waitingList) {
        this.jdbc=jdbc; this.access=access; this.stations=stations; this.banks=banks; this.waitingList=waitingList;
    }
    @Transactional(readOnly=true)
    public PageResponse<MaintenanceResponse> list(String status, String query, int page, int size) {
        return list(status, query, null, null, page, size);
    }
    /**
     * @param minCrack lowest measured crack percent to keep; null keeps every request
     * @param sort "severity" puts the worst measured damage first, anything else keeps newest first
     */
    @Transactional(readOnly=true)
    public PageResponse<MaintenanceResponse> list(String status, String query, Double minCrack, String sort,
                                                  int page, int size) {
        page=Math.max(0,page); size=Math.min(100,Math.max(1,size));
        StringBuilder where=new StringBuilder(" WHERE 1=1"); List<Object> args=new ArrayList<>();
        if(status!=null&&!status.isBlank()){where.append(" AND m.status=?");args.add(status.toUpperCase());}
        if(query!=null&&!query.isBlank()){where.append(" AND (m.reference LIKE ? OR m.issue_description LIKE ? OR s.name LIKE ? OR p.serial_number LIKE ?)");String q="%"+query.trim()+"%";args.add(q);args.add(q);args.add(q);args.add(q);}
        if(minCrack!=null){where.append(" AND m.crack_percent IS NOT NULL AND m.crack_percent>=?");args.add(minCrack);}
        String from=" FROM maintenance_requests m LEFT JOIN stations s ON s.id=m.station_id LEFT JOIN powerbanks p ON p.id=m.powerbank_id LEFT JOIN users u ON u.id=m.assigned_to LEFT JOIN maintenance_notes n ON n.id=(SELECT MAX(n2.id) FROM maintenance_notes n2 WHERE n2.maintenance_request_id=m.id)";
        Long total=jdbc.queryForObject("SELECT COUNT(*)"+from+where,Long.class,args.toArray());
        args.add(size);args.add((long)page*size);
        String order = "severity".equalsIgnoreCase(sort)
                ? STATUS_ORDER+",m.crack_percent IS NULL,m.crack_percent DESC,m.created_at DESC"
                : STATUS_ORDER+",m.created_at DESC";
        List<MaintenanceResponse> rows=jdbc.query("""
                SELECT m.id,m.reference,m.station_id,s.name station_name,m.powerbank_id,p.serial_number,
                       m.issue_description,m.priority,m.status,m.assigned_to,u.full_name assignee_name,
                       n.note latest_note,m.created_at,
                """+crackColumns()+" "+from.trim()+where+" ORDER BY "+order+" LIMIT ? OFFSET ?",
                (rs,i)->map(rs),args.toArray());
        long count=total==null?0:total;
        return new PageResponse<>(rows,page,size,count,(int)Math.ceil(count/(double)size));
    }
    public MaintenanceResponse create(long actorId, MaintenanceCreateRequest request) {
        if ((request.stationId()==null)==(request.powerBankId()==null))
            throw new ApiException(HttpStatus.BAD_REQUEST,"MAINTENANCE_TARGET_REQUIRED","Choose either a station or a PowerBank.");
        if(request.stationId()!=null && stations.findById(request.stationId()).isEmpty())
            throw new ApiException(HttpStatus.NOT_FOUND,"STATION_NOT_FOUND","Station not found.");
        if(request.powerBankId()!=null && banks.findById(request.powerBankId()).isEmpty())
            throw new ApiException(HttpStatus.NOT_FOUND,"POWERBANK_NOT_FOUND","PowerBank not found.");
        String priority=request.priority()==null?"MEDIUM":request.priority();
        String reference="MNT-"+UUID.randomUUID().toString().replace("-","").substring(0,10).toUpperCase();
        jdbc.update("INSERT INTO maintenance_requests(reference,station_id,powerbank_id,issue_description,priority,status,created_by) VALUES(?,?,?,?,?,'OPEN',?)",
                reference,request.stationId(),request.powerBankId(),request.issueDescription().trim(),priority,actorId);
        Long id=jdbc.queryForObject("SELECT id FROM maintenance_requests WHERE reference=?",Long.class,reference);
        if(request.note()!=null&&!request.note().isBlank()) addNote(id,actorId,request.note());
        if(request.powerBankId()!=null) banks.findById(request.powerBankId()).ifPresent(bank->{
            if(bank.getStatus()==PowerBankStatus.AVAILABLE) bank.setStatus(PowerBankStatus.UNAVAILABLE);
        });
        return byId(id);
    }
    public MaintenanceResponse update(long id,long actorId,MaintenanceUpdateRequest request) {
        var current=byId(id);
        if ("COMPLETED".equals(current.status()) || "CANCELLED".equals(current.status()))
            throw new ApiException(HttpStatus.CONFLICT,"MAINTENANCE_CLOSED","Completed or cancelled requests cannot be changed.");
        if ("COMPLETED".equals(request.status()) && current.powerBankId()!=null) {
            var bank = banks.findById(current.powerBankId()).orElse(null);
            if (bank != null && bank.getStatus()==PowerBankStatus.RENTED)
                throw new ApiException(HttpStatus.CONFLICT,"POWERBANK_STILL_RENTED","A rented PowerBank cannot be marked repaired.");
        }
        if(request.assignedTo()!=null){
            access.requireStaff(request.assignedTo());
            jdbc.update("UPDATE maintenance_requests SET assigned_to=?,status=CASE WHEN status='OPEN' THEN 'ASSIGNED' ELSE status END WHERE id=?",request.assignedTo(),id);
        }
        if(request.status()!=null) jdbc.update("UPDATE maintenance_requests SET status=? WHERE id=?",request.status(),id);
        if(request.note()!=null&&!request.note().isBlank()) addNote(id,actorId,request.note());
        if("COMPLETED".equals(request.status()) && current.powerBankId()!=null) {
            banks.findById(current.powerBankId()).ifPresent(bank->{
                if(bank.getStatus()==PowerBankStatus.UNAVAILABLE){bank.setStatus(PowerBankStatus.AVAILABLE);if(bank.getStation()!=null)waitingList.promoteForAvailableStock(bank.getStation().getId(),1);}
            });
        }
        return byId(id);
    }
    private void addNote(long id,long authorId,String note){jdbc.update("INSERT INTO maintenance_notes(maintenance_request_id,author_id,note) VALUES(?,?,?)",id,authorId,note.trim());}
    private MaintenanceResponse byId(long id){
        // Built as one string on purpose: a text block drops the newline before its
        // closing delimiter, which once glued the last column to FROM.
        String sql = "SELECT m.id,m.reference,m.station_id,s.name station_name,m.powerbank_id,p.serial_number,"
                + "m.issue_description,m.priority,m.status,m.assigned_to,u.full_name assignee_name,"
                + "(SELECT n.note FROM maintenance_notes n WHERE n.maintenance_request_id=m.id ORDER BY n.id DESC LIMIT 1) latest_note,"
                + "m.created_at," + crackColumns() + " "
                + "FROM maintenance_requests m LEFT JOIN stations s ON s.id=m.station_id "
                + "LEFT JOIN powerbanks p ON p.id=m.powerbank_id LEFT JOIN users u ON u.id=m.assigned_to WHERE m.id=?";
        List<MaintenanceResponse> rows=jdbc.query(sql,(rs,i)->map(rs),id);
        if(rows.isEmpty())throw new ApiException(HttpStatus.NOT_FOUND,"MAINTENANCE_NOT_FOUND","Maintenance request not found.");return rows.get(0);
    }
    private static String crackColumns(){
        return CrackMeasureSchema.ready ? CRACK_COLUMNS : NO_CRACK_COLUMNS;
    }
    private static MaintenanceResponse map(ResultSet rs) throws SQLException {
        return new MaintenanceResponse(rs.getLong("id"),rs.getString("reference"),
                toLong(rs.getObject("station_id")),rs.getString("station_name"),toLong(rs.getObject("powerbank_id")),
                rs.getString("serial_number"),rs.getString("issue_description"),rs.getString("priority"),
                rs.getString("status"),toLong(rs.getObject("assigned_to")),rs.getString("assignee_name"),
                rs.getString("latest_note"),rs.getTimestamp("created_at").toInstant(),
                toDouble(rs.getObject("crack_percent")),toInt(rs.getObject("crack_regions")),
                toDouble(rs.getObject("crack_largest_area_pct")),toInt(rs.getObject("crack_photos")),
                toInt(rs.getObject("analysis_width")),rs.getString("crack_method"));
    }
    private static Long toLong(Object val){return val instanceof Number n?n.longValue():null;}
    private static Double toDouble(Object val){return val instanceof Number n?n.doubleValue():null;}
    private static Integer toInt(Object val){return val instanceof Number n?n.intValue():null;}
}
