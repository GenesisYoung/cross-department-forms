package com.factory.collab.ppw;

import com.factory.collab.ppw.PpwDtos.ErpLine;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Database side of the sync, separate from the ERP read so no MySQL transaction is open while the ERP answers. */
@Service
@RequiredArgsConstructor
public class PpwStore {
    private final PpwOrderRepository orders;
    private final PpwSyncStateRepository states;

    /** Mirrors the ERP lines. Never touches the manual columns. */
    @Transactional
    public void apply(List<ErpLine> lines, Instant now) {
        PpwSyncState state = states.lock();
        Map<String, PpwOrder> known = new HashMap<>();
        for (PpwOrder o : orders.findAll()) known.put(o.getSourceKey(), o);

        for (ErpLine line : lines) {
            PpwOrder o = known.remove(line.sourceKey());
            if (o == null) {
                if (line.productionFinished()) continue;
                o = new PpwOrder();
                o.setSourceKey(line.sourceKey());
            }
            o.setOrderNo(line.orderNo());
            o.setOrderDate(line.orderDate());
            o.setCustomer(line.customer());
            o.setCustomerItem(line.customerItem());
            o.setProductCode(line.productCode());
            o.setDescription(line.description());
            o.setSalesperson(line.salesperson());
            o.setQuantity(line.quantity());
            o.setDueDate(line.dueDate());
            o.setProducedQty(line.producedQty());
            o.setHasWorkOrder(line.hasWorkOrder());
            o.setErpPackagingDocs(line.packagingEntered());
            o.setErpBareLampBom(line.bareLampEntered());
            o.setActive(!line.productionFinished());
            orders.save(o);
        }
        // Left over: closed or deleted in the ERP. Hidden, not deleted, so manual values survive a reopen.
        known.values().forEach(o -> o.setActive(false));

        state.setLastAttemptAt(now);
        state.setLastSuccessAt(now);
        state.setLastError(null);
    }

    @Transactional
    public void fail(String error, Instant now) {
        PpwSyncState state = states.lock();
        state.setLastAttemptAt(now);
        state.setLastError(error);
    }

    @Transactional(readOnly = true)
    public boolean hasActiveRows() {
        return !orders.findByActiveTrue().isEmpty();
    }
}
