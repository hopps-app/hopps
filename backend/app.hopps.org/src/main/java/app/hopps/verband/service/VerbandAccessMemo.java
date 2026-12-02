package app.hopps.verband.service;

import app.hopps.verband.repository.VerbandRepository.Managed;
import jakarta.enterprise.context.RequestScoped;

import java.util.HashMap;
import java.util.Map;

/**
 * What {@link VerbandAccess} found out about a person within the current request, so that the resolver, the permission
 * checks and the activity recording ask the database once per request rather than once per question. Writes that change
 * what a person manages (appointing, removing, creating a sub-association) forget it again.
 */
@RequestScoped
class VerbandAccessMemo {

    private final Map<Long, Managed> byMember = new HashMap<>();

    Managed get(Long memberId) {
        return byMember.get(memberId);
    }

    void put(Long memberId, Managed managed) {
        byMember.put(memberId, managed);
    }

    void forget(Long memberId) {
        byMember.remove(memberId);
    }

    void clear() {
        byMember.clear();
    }
}
