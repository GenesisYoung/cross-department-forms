package com.factory.collab.ppw;

import com.factory.collab.config.AuthUser;
import com.factory.collab.config.CurrentUser;
import com.factory.collab.ppw.PpwDtos.EditRequest;
import com.factory.collab.ppw.PpwDtos.Ledger;
import com.factory.collab.ppw.PpwDtos.TextEditRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** Every call answers with the whole ledger: one cycle time can change other rows of the same product. */
@RestController
@RequestMapping("/api/ppw")
@RequiredArgsConstructor
public class PpwController {
    private final PpwService service;
    private final PpwSyncService syncService;

    @GetMapping
    public Ledger ledger() {
        return service.ledger(CurrentUser.get());
    }

    @PatchMapping("/{id}")
    public Ledger edit(@PathVariable Long id, @Valid @RequestBody EditRequest request) {
        AuthUser user = CurrentUser.get();
        service.edit(user, id, request);
        return service.ledger(user);
    }

    @PatchMapping("/{id}/text")
    public Ledger editText(@PathVariable Long id, @Valid @RequestBody TextEditRequest request) {
        AuthUser user = CurrentUser.get();
        service.editText(user, id, request);
        return service.ledger(user);
    }

    @PostMapping("/sync")
    public Ledger sync() {
        AuthUser user = CurrentUser.get();
        service.requireSync(user);
        syncService.sync();
        return service.ledger(user);
    }
}
