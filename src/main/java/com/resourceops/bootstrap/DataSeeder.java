package com.resourceops.bootstrap;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.common.enums.Role;
import com.resourceops.quota.entity.TeamQuota;
import com.resourceops.quota.repository.TeamQuotaRepository;
import com.resourceops.team.entity.Team;
import com.resourceops.team.repository.TeamRepository;
import com.resourceops.user.entity.UserAccount;
import com.resourceops.user.repository.UserAccountRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

@Configuration
public class DataSeeder {

    @Bean
    CommandLineRunner seedDemoData(SeedService seedService) {
        return args -> seedService.seed();
    }

    @Bean
    SeedService seedService(
            TeamRepository teamRepository,
            UserAccountRepository userAccountRepository,
            TeamQuotaRepository teamQuotaRepository,
            PasswordEncoder passwordEncoder,
            Clock clock
    ) {
        return new SeedService(teamRepository, userAccountRepository, teamQuotaRepository, passwordEncoder, clock);
    }

    static class SeedService {

        private final TeamRepository teamRepository;
        private final UserAccountRepository userAccountRepository;
        private final TeamQuotaRepository teamQuotaRepository;
        private final PasswordEncoder passwordEncoder;
        private final Clock clock;

        SeedService(
                TeamRepository teamRepository,
                UserAccountRepository userAccountRepository,
                TeamQuotaRepository teamQuotaRepository,
                PasswordEncoder passwordEncoder,
                Clock clock
        ) {
            this.teamRepository = teamRepository;
            this.userAccountRepository = userAccountRepository;
            this.teamQuotaRepository = teamQuotaRepository;
            this.passwordEncoder = passwordEncoder;
            this.clock = clock;
        }

        @Transactional
        public void seed() {
            if (userAccountRepository.findByEmail("developer@resourceops.dev").isPresent()) {
                return;
            }

            Instant now = Instant.now(clock);
            Team payment = teamRepository.save(new Team("Payment", "Payments and billing engineering", now));
            Team analytics = teamRepository.save(new Team("Analytics", "Data platform and analytics engineering", now));
            Team platform = teamRepository.save(new Team("Platform", "Internal platform and SRE", now));

            createUser("developer@resourceops.dev", "Payment Developer", Role.DEVELOPER, payment, now);
            createUser("lead@resourceops.dev", "Payment Team Lead", Role.TEAM_LEAD, payment, now);
            createUser("analytics-dev@resourceops.dev", "Analytics Developer", Role.DEVELOPER, analytics, now);
            createUser("analytics-lead@resourceops.dev", "Analytics Team Lead", Role.TEAM_LEAD, analytics, now);
            createUser("platform@resourceops.dev", "Platform Admin", Role.PLATFORM_ADMIN, platform, now);
            createUser("auditor@resourceops.dev", "Internal Auditor", Role.AUDITOR, platform, now);
            createUser("security@resourceops.dev", "Security Admin", Role.SECURITY_ADMIN, platform, now);

            seedQuotas(payment, Map.of(
                    ResourceType.KAFKA_TOPIC, 20L,
                    ResourceType.DATABASE_SCHEMA, 30L,
                    ResourceType.REDIS_NAMESPACE, 10L,
                    ResourceType.STORAGE_BUCKET, 500L
            ), now);
            seedQuotas(analytics, Map.of(
                    ResourceType.KAFKA_TOPIC, 30L,
                    ResourceType.DATABASE_SCHEMA, 25L,
                    ResourceType.REDIS_NAMESPACE, 15L,
                    ResourceType.STORAGE_BUCKET, 1000L
            ), now);
            seedQuotas(platform, Map.of(
                    ResourceType.KAFKA_TOPIC, 100L,
                    ResourceType.DATABASE_SCHEMA, 100L,
                    ResourceType.REDIS_NAMESPACE, 100L,
                    ResourceType.STORAGE_BUCKET, 5000L
            ), now);
        }

        private void createUser(String email, String displayName, Role role, Team team, Instant now) {
            userAccountRepository.save(new UserAccount(
                    email,
                    passwordEncoder.encode("password123"),
                    displayName,
                    role,
                    team,
                    now
            ));
        }

        private void seedQuotas(Team team, Map<ResourceType, Long> quotas, Instant now) {
            quotas.forEach((type, limit) -> teamQuotaRepository.save(new TeamQuota(team, type, limit, now)));
        }
    }
}
