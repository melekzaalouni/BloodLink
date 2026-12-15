package tn.bloodlink.hospital.projection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "hospital_workflow_projection")
public class WorkflowSnapshot {
    @Id private Long id;
    @Column(nullable = false, length = 20) private String hospitalCode;
    @Column(nullable = false, length = 20) private String bankCode;
    @Column(nullable = false, length = 3) private String bloodType;
    @Column(nullable = false) private int units;
    @Column(nullable = false, length = 10) private String state;
    @Column(nullable = false) private long revision;

    protected WorkflowSnapshot() { }
    WorkflowSnapshot(long id) { this.id = id; }
    long apply(long version, String hospital, String bank, String type, int quantity, String nextState) {
        if (version > revision) {
            revision = version; hospitalCode = hospital; bankCode = bank; bloodType = type; units = quantity; state = nextState;
        }
        return revision;
    }
    public String getState() { return state; }
    public long getRevision() { return revision; }
}
