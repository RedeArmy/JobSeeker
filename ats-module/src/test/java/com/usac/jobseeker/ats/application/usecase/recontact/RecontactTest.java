package com.usac.jobseeker.ats.application.usecase.recontact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.ats.application.support.InvitationStorePort;
import com.usac.jobseeker.ats.application.support.PastCandidates;
import com.usac.jobseeker.ats.application.support.RecontactScopePort;
import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateCommand;
import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateService;
import com.usac.jobseeker.ats.application.usecase.listmyinvitations.ListMyInvitationsService;
import com.usac.jobseeker.ats.application.usecase.listpastcandidates.ListPastCandidatesService;
import com.usac.jobseeker.ats.application.usecase.listpastcandidates.PastCandidate;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactLedgerPort;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactQuota;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactQuotaPolicy;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactCommand;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactService;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationCommand;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationService;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedApplication;
import com.usac.jobseeker.ats.domain.model.RecontactInvitation;
import com.usac.jobseeker.common.domain.error.ContactDeniedException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * BR-VIS-09 a 11: de los procesos anteriores solo la referencia; se invita a una vacante de la
 * empresa actual y aceptar es postular.
 */
class RecontactTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId ana = new AccountId(UUID.randomUUID());
  private final AccountId beto = new AccountId(UUID.randomUUID());
  private final UUID formerJob = UUID.randomUUID();
  private final UUID newJob = UUID.randomUUID();
  private final Set<UUID> invitable = new HashSet<>(Set.of(newJob));
  // BR-VIS-12: una vacante propia y abierta, sin exigir empresa.
  private final UUID ownJob = UUID.randomUUID();
  private final Set<UUID> contactable = new HashSet<>(Set.of(ownJob));
  private final UUID anaProfile = UUID.randomUUID();
  private final List<UUID> former = new ArrayList<>(List.of(formerJob));
  private final Map<AccountId, ContactableCandidatesPort.Candidate> open = new LinkedHashMap<>();
  private final Map<UUID, RecontactInvitation> invitations = new HashMap<>();
  private final Set<String> inProcess = new HashSet<>();
  private final List<String> notices = new ArrayList<>();
  private final List<SubmitApplicationCommand> submitted = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private boolean isRecruiter = true;
  private boolean isCandidate = true;
  private boolean independent;
  private boolean unavailable;
  private int alreadySent;
  private final Clock clock = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC);

  private final InvitationStorePort store =
      new InvitationStorePort() {
        @Override
        public List<AccountId> applicantsOf(Collection<UUID> jobs, int limit) {
          assertThat(jobs).containsExactly(formerJob);
          return List.of(ana, beto, recruiter);
        }

        @Override
        public boolean alreadyInProcess(AccountId candidate, UUID job) {
          return inProcess.contains(candidate + "/" + job);
        }

        @Override
        public boolean insert(RecontactInvitation invitation) {
          inProcess.add(invitation.candidate() + "/" + invitation.jobPostingId());
          invitations.put(invitation.id(), invitation);
          return true;
        }

        @Override
        public Optional<RecontactInvitation> find(UUID id) {
          return Optional.ofNullable(invitations.get(id));
        }

        @Override
        public List<RecontactInvitation> pendingOf(AccountId candidate) {
          return invitations.values().stream()
              .filter(i -> i.candidate().equals(candidate))
              .filter(i -> i.status() == RecontactInvitation.Status.PENDING)
              .toList();
        }

        @Override
        public boolean decide(
            UUID id, RecontactInvitation.Status status, UUID application, Instant at) {
          RecontactInvitation i = invitations.get(id);
          invitations.put(
              id,
              new RecontactInvitation(
                  id,
                  i.recruiter(),
                  i.candidate(),
                  i.jobPostingId(),
                  status,
                  i.createdAt(),
                  i.origin()));
          return true;
        }
      };

  private final RecontactScopePort scope =
      new RecontactScopePort() {
        @Override
        public List<UUID> formerPostings(AccountId who) {
          return former;
        }

        @Override
        public boolean canInviteTo(AccountId who, UUID job) {
          return invitable.contains(job);
        }

        @Override
        public boolean canContactFor(AccountId who, UUID job) {
          return contactable.contains(job);
        }

        @Override
        public List<Posting> invitablePostings(AccountId who) {
          return List.of();
        }
      };

  private final ActorCapabilityPort capabilities =
      new ActorCapabilityPort() {
        @Override
        public boolean isCandidate(AccountId account) {
          return isCandidate;
        }

        @Override
        public boolean isRecruiter(AccountId account) {
          return isRecruiter;
        }
      };

  private final PastCandidates past =
      new PastCandidates(
          store,
          scope,
          (who, accounts) -> {
            // BR-ACCT-05: nunca uno mismo entre los que se preguntan.
            assertThat(accounts).isNotEmpty().doesNotContain(recruiter);
            return open;
          });

  private final InviteCandidateService invite =
      new InviteCandidateService(
          capabilities,
          new InviteCandidateService.Targets(scope, past),
          new InviteCandidateService.Writes(store, (a, type) -> notices.add(type), entry -> {}),
          (u, o) -> metrics.add(u + ":" + o),
          clock,
          UUID::randomUUID);

  private final RespondInvitationService respond =
      new RespondInvitationService(
          store,
          scope,
          command -> {
            submitted.add(command);
            return new SubmittedApplication(
                UUID.randomUUID(), command.jobPostingId(), "ACTIVE", "NEW", 1, Instant.EPOCH);
          },
          (a, type) -> notices.add(type),
          (u, o) -> metrics.add(u + ":" + o),
          clock,
          entry -> {});

  // Lo que `matching` resolvería: solo el perfil de Ana se le mostró a este reclutador.
  private final RequestCandidateContactService contact =
      new RequestCandidateContactService(
          capabilities,
          new RequestCandidateContactService.Reach(
              (who, job, profile) -> {
                if (!profile.equals(anaProfile)) {
                  throw new NotFoundException();
                }
                return ana;
              },
              scope,
              new ContactQuota(
                  new ContactQuotaPolicy(
                      new ContactQuotaPolicy.Limit(30, 5),
                      new ContactQuotaPolicy.Limit(10, 0),
                      Duration.ofHours(24)),
                  who -> independent,
                  (candidate, who) -> unavailable,
                  new FixedLedger(),
                  clock)),
          new RequestCandidateContactService.Writes(
              store, (a, type) -> notices.add(type), entry -> {}),
          (u, o) -> metrics.add(u + ":" + o),
          clock,
          UUID::randomUUID);

  private final class FixedLedger implements ContactLedgerPort {
    @Override
    public void lock(AccountId who) {
      // Sin base no hay nada que serializar.
    }

    @Override
    public Sent since(AccountId who, Instant from) {
      return new Sent(alreadySent, 0);
    }

    @Override
    public void markToUnavailable(UUID invitationId) {
      metrics.add("to_unavailable");
    }
  }

  // BR-MSG-04 y 06: la negativa no deja invitación ni aviso y queda contada en la métrica.
  @Test
  void aContactOverTheLimitLeavesNothingBehindAndIsCounted() {
    var request = new RequestCandidateContactCommand(recruiter, ownJob, anaProfile);
    alreadySent = 30;
    assertThatThrownBy(() -> contact.execute(request)).isInstanceOf(ContactDeniedException.class);
    alreadySent = 0;
    independent = true;
    unavailable = true;
    assertThatThrownBy(() -> contact.execute(request)).isInstanceOf(ContactDeniedException.class);

    assertThat(invitations).isEmpty();
    assertThat(notices).isEmpty();
    assertThat(metrics)
        .containsExactly(
            "request_candidate_contact:quota_exceeded",
            "request_candidate_contact:unavailable_not_allowed");

    independent = false;
    contact.execute(request);
    assertThat(metrics).contains("to_unavailable");
  }

  private void anaIsOpen() {
    open.put(ana, new ContactableCandidatesPort.Candidate("Ana", "Backend"));
  }

  @Test
  void onlyThoseWhoLetThemselvesBeContactedAreListedByName() {
    open.put(beto, new ContactableCandidatesPort.Candidate("Beto", null));
    anaIsOpen();
    var list = new ListPastCandidatesService(capabilities, past, (u, o) -> {});

    assertThat(list.execute(recruiter))
        .extracting(PastCandidate::fullName)
        .containsExactly("Ana", "Beto");
    former.clear();
    assertThat(list.execute(recruiter)).isEmpty();
    isRecruiter = false;
    assertThatThrownBy(() -> list.execute(recruiter))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void anInvitationGoesOnlyToAPastContactableCandidateAndANewCompanyPosting() {
    anaIsOpen();
    var notPast = new InviteCandidateCommand(recruiter, beto, newJob);
    var otherJob = new InviteCandidateCommand(recruiter, ana, formerJob);
    var good = new InviteCandidateCommand(recruiter, ana, newJob);

    assertThatThrownBy(() -> invite.execute(notPast)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> invite.execute(otherJob)).isInstanceOf(NotFoundException.class);
    invite.execute(good);
    assertThatThrownBy(() -> invite.execute(good)).isInstanceOf(InvalidStateException.class);

    assertThat(notices).containsExactly("RECONTACT_INVITATION");
    assertThat(new ListMyInvitationsService(capabilities, store).execute(ana).get(0).jobPostingId())
        .isEqualTo(newJob);
    isRecruiter = false;
    assertThatThrownBy(() -> invite.execute(good)).isInstanceOf(ForbiddenCapabilityException.class);
  }

  // BR-VIS-10: aceptar es postular; nada más crea el proceso nuevo.
  @Test
  void acceptingAppliesAndOnlyTheInvitedCandidateCanAnswerOnce() {
    anaIsOpen();
    UUID id = invite.execute(new InviteCandidateCommand(recruiter, ana, newJob));
    var stranger = new RespondInvitationCommand(beto, id, true);
    var accept = new RespondInvitationCommand(ana, id, true);

    assertThatThrownBy(() -> respond.execute(stranger)).isInstanceOf(NotFoundException.class);
    assertThat(respond.execute(accept)).isPresent();
    assertThatThrownBy(() -> respond.execute(accept)).isInstanceOf(NotFoundException.class);

    assertThat(submitted)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.candidate()).isEqualTo(ana);
              assertThat(c.jobPostingId()).isEqualTo(newJob);
            });
    assertThat(notices).contains("INVITATION_ACCEPTED");
  }

  @Test
  void decliningAppliesNothingAndAClosedPostingCannotBeAccepted() {
    anaIsOpen();
    UUID first = invite.execute(new InviteCandidateCommand(recruiter, ana, newJob));
    assertThat(respond.execute(new RespondInvitationCommand(ana, first, false))).isEmpty();
    UUID otherJob = UUID.randomUUID();
    invitable.add(otherJob);
    UUID second = invite.execute(new InviteCandidateCommand(recruiter, ana, otherJob));
    invitable.remove(otherJob);
    var accept = new RespondInvitationCommand(ana, second, true);

    assertThatThrownBy(() -> respond.execute(accept)).isInstanceOf(InvalidStateException.class);
    assertThat(submitted).isEmpty();
    isCandidate = false;
    var list = new ListMyInvitationsService(capabilities, store);
    assertThatThrownBy(() -> list.execute(ana)).isInstanceOf(ForbiddenCapabilityException.class);
  }

  // ---- BR-VIS-12 y 13: la solicitud de contacto a un sugerido ----

  @Test
  void aContactRequestReachesTheSuggestedCandidateWithItsOriginAndAcceptingApplies() {
    UUID id = contact.execute(new RequestCandidateContactCommand(recruiter, ownJob, anaProfile));

    assertThat(invitations.get(id).origin()).isEqualTo(RecontactInvitation.Origin.SUGGESTION);
    assertThat(notices).containsExactly("CONTACT_REQUEST");
    assertThat(new ListMyInvitationsService(capabilities, store).execute(ana).get(0).origin())
        .isEqualTo("SUGGESTION");
    // Sin empresa: al aceptar vale la regla de su origen, no la del recontacto.
    assertThat(respond.execute(new RespondInvitationCommand(ana, id, true))).isPresent();
    assertThat(submitted)
        .singleElement()
        .satisfies(c -> assertThat(c.jobPostingId()).isEqualTo(ownJob));
    assertThat(metrics).contains("request_candidate_contact:requested");
  }

  @Test
  void aPostingThatIsNotOpenOrAProfileThatWasNotShownIsNotFound() {
    var notOwn = new RequestCandidateContactCommand(recruiter, UUID.randomUUID(), anaProfile);
    var notShown = new RequestCandidateContactCommand(recruiter, ownJob, UUID.randomUUID());

    assertThatThrownBy(() -> contact.execute(notOwn)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> contact.execute(notShown)).isInstanceOf(NotFoundException.class);
    assertThat(invitations).isEmpty();
    assertThat(notices).isEmpty();
  }

  @Test
  void oneInvitationPerCandidateAndPostingWhateverItsOrigin() {
    var request = new RequestCandidateContactCommand(recruiter, ownJob, anaProfile);
    inProcess.add(ana + "/" + ownJob);

    assertThatThrownBy(() -> contact.execute(request)).isInstanceOf(InvalidStateException.class);
    isRecruiter = false;
    assertThatThrownBy(() -> contact.execute(request))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void aSuggestedPostingThatClosedCannotBeAccepted() {
    UUID id = contact.execute(new RequestCandidateContactCommand(recruiter, ownJob, anaProfile));
    contactable.remove(ownJob);
    var accept = new RespondInvitationCommand(ana, id, true);

    assertThatThrownBy(() -> respond.execute(accept)).isInstanceOf(InvalidStateException.class);
    assertThat(submitted).isEmpty();
  }
}
