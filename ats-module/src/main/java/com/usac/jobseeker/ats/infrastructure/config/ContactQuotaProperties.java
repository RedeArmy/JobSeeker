package com.usac.jobseeker.ats.infrastructure.config;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactQuotaPolicy;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Los topes de contactos nuevos (BR-MSG-06), configurables sin tocar código. */
@ConfigurationProperties("jobseeker.ats.contact-quota")
record ContactQuotaProperties(
    @DefaultValue("30") int companyTotal,
    @DefaultValue("5") int companyUnavailable,
    @DefaultValue("10") int independentTotal,
    @DefaultValue("0") int independentUnavailable,
    @DefaultValue("24h") Duration window) {

  ContactQuotaPolicy policy() {
    return new ContactQuotaPolicy(
        new ContactQuotaPolicy.Limit(companyTotal, companyUnavailable),
        new ContactQuotaPolicy.Limit(independentTotal, independentUnavailable),
        window);
  }
}
