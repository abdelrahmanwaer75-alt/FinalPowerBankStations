package datastructure.services;

import datastructure.models.PowerBank;
import datastructure.models.WaitingRequest;
import datastructure.queue.GlobalWaitingQueue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * The rules the demo console used to keep inside its window: a hold that runs out
 * expires and hands its unit to whoever is waiting, and a unit only moves between
 * statuses the rules allow. They are here because they are the database's business,
 * not the screen's.
 */
public final class ReservationHousekeeping {

    private ReservationHousekeeping() {
    }

    public static void expireDueReservations(Connection db)throws SQLException {
        boolean ownsTransaction=db.getAutoCommit();
        if(ownsTransaction)db.setAutoCommit(false);
        try {
            List<long[]> expired=new ArrayList<>();
            try(Statement q=db.createStatement();ResultSet r=q.executeQuery("SELECT r.id,r.station_id,r.powerbank_id,COALESCE(p.status,'') bank_status FROM reservations r LEFT JOIN powerbanks p ON p.id=r.powerbank_id WHERE r.status IN ('PENDING','CONFIRMED') AND r.expires_at<=CURRENT_TIMESTAMP FOR UPDATE")) {
                while(r.next())expired.add(new long[]{r.getLong("id"),r.getLong("station_id"),r.getLong("powerbank_id"),"RESERVED".equals(r.getString("bank_status"))?1:0});
            }
            for(long[] reservation:expired) {
                try(PreparedStatement u=db.prepareStatement("UPDATE reservations SET status='EXPIRED' WHERE id=? AND status IN ('PENDING','CONFIRMED')")) {u.setLong(1,reservation[0]);u.executeUpdate();}
                if(reservation[2]>0&&reservation[3]==1) {
                    setPowerBankStatus(db,reservation[2],"AVAILABLE");
                    promoteWaitingForStation(db,reservation[1],reservation[2]);
                }
            }
            if(ownsTransaction)db.commit();
        } catch(SQLException exception) {
            if(ownsTransaction)db.rollback();
            throw exception;
        } finally {
            if(ownsTransaction)db.setAutoCommit(true);
        }
    }

    public static boolean promoteWaitingForStation(Connection db,long stationId,long bankId)throws SQLException {
        GlobalWaitingQueue queue=new GlobalWaitingQueue();
        try(PreparedStatement q=db.prepareStatement("SELECT id,user_id,station_id,created_at,status FROM waiting_list WHERE status='WAITING' ORDER BY created_at,id FOR UPDATE")) {
            try(ResultSet r=q.executeQuery()) {
                while(r.next())queue.enqueue(new WaitingRequest(r.getLong("id"),r.getLong("user_id"),r.getLong("station_id"),r.getString("created_at"),r.getString("status")));
            }
        }
        PowerBank available=new PowerBank(bankId,"AVAILABLE",stationId);
        WaitingRequest next=PowerBankService.assignNextWaitingRequest(queue,available);
        if(next==null)return false;
        try(PreparedStatement update=db.prepareStatement("UPDATE waiting_list SET status='FULFILLED' WHERE id=? AND status='WAITING'")) {
            update.setLong(1,next.getRequestId());
            if(update.executeUpdate()!=1)throw new SQLException("The selected waiting request changed before it could be assigned.");
        }
        try(PreparedStatement reservation=db.prepareStatement("INSERT INTO reservations (user_id,station_id,powerbank_id,status,expires_at) VALUES (?,?,?,'PENDING',DATE_ADD(CURRENT_TIMESTAMP,INTERVAL 15 MINUTE))")) {
            reservation.setLong(1,next.getCustomerId());reservation.setLong(2,stationId);reservation.setLong(3,bankId);reservation.executeUpdate();
        }
        setPowerBankStatus(db,bankId,"RESERVED");
        return true;
    }

    public static void setPowerBankStatus(Connection db,long bankId,String status)throws SQLException {
        String current;
        try(PreparedStatement query=db.prepareStatement("SELECT status FROM powerbanks WHERE id=? FOR UPDATE")) {
            query.setLong(1,bankId);
            try(ResultSet row=query.executeQuery()) {
                if(!row.next()) throw new SQLException("The assigned PowerBank no longer exists.");
                current=row.getString(1);
            }
        }
        if(!PowerBankService.canTransitionPowerBankStatus(current,status))
            throw new SQLException("Invalid PowerBank status transition from " + current + " to " + status + ".");
        if(current.equals(status)) return;
        try(PreparedStatement update=db.prepareStatement("UPDATE powerbanks SET status=? WHERE id=? AND status=?")) {
            update.setString(1,status); update.setLong(2,bankId); update.setString(3,current);
            if(update.executeUpdate()!=1) throw new SQLException("The PowerBank status changed before the update could be saved.");
        }
    }
}
