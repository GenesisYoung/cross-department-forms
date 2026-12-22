package com.factory.collab.ppw;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "ppw_sync_state")
@Getter
@Setter
@NoArgsConstructor
public class PpwSyncState {
    public static final int ID = 1;

    @Id
    private Integer id;
    private Instant lastAttemptAt;
    private Instant lastSuccessAt;
    /** Suffix of a "ppw.sync.*" message key, or null after a successful sync. */
    private String lastError;
}
