package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Las notas internas en memoria, con las condiciones por autor que impone la base. */
public final class InMemoryNotes implements ApplicationNotesStorePort {

  public final List<ApplicationNote> rows = new ArrayList<>();

  @Override
  public List<ApplicationNote> findByApplication(UUID applicationId) {
    return rows.stream()
        .filter(n -> n.applicationId().equals(applicationId))
        .sorted(Comparator.comparing(ApplicationNote::createdAt))
        .toList();
  }

  @Override
  public void insert(ApplicationNote note) {
    rows.add(note);
  }

  @Override
  public boolean update(UUID noteId, AccountId author, String body, Instant now) {
    for (int i = 0; i < rows.size(); i++) {
      ApplicationNote n = rows.get(i);
      if (n.id().equals(noteId) && n.isBy(author) && !n.erased()) {
        rows.set(
            i,
            new ApplicationNote(
                n.id(), n.applicationId(), n.author(), body, n.createdAt(), now, false));
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean delete(UUID noteId, AccountId author) {
    return rows.removeIf(n -> n.id().equals(noteId) && n.isBy(author));
  }

  /** Para la prueba: la anonimización vacía por postulación, que aquí no se sabe de quién es. */
  public final List<AccountId> erasedFor = new ArrayList<>();

  @Override
  public int eraseNotesOf(AccountId candidate, Instant now) {
    erasedFor.add(candidate);
    return erasedFor.size() == 1 ? 1 : 0;
  }
}
