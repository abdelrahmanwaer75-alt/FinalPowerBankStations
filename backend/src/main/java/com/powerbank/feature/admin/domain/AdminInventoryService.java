package com.powerbank.feature.admin.domain;
import com.powerbank.feature.station.presentation.PowerBankRow;
import com.powerbank.feature.station.data.PowerBankRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
@Service
public class AdminInventoryService {
    private final PowerBankRepository banks;
    public AdminInventoryService(PowerBankRepository banks){this.banks=banks;}
    @Transactional(readOnly=true)
    public List<PowerBankRow> powerBanks(){return banks.findAllWithStation().stream().map(b->new PowerBankRow(b.getId(),b.getSerialNumber(),b.getModel(),b.getStatus().name(),b.getStation()==null?null:b.getStation().getId(),b.getStation()==null?null:b.getStation().getName())).toList();}
}
