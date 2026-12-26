package com.portfolio.baia.user;

import com.portfolio.baia.common.PageResponse;
import com.portfolio.baia.common.Paging;
import com.portfolio.baia.tenant.CurrentTenant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Equipe visível a qualquer usuário do tenant, para exibir e escolher responsáveis. Só id e nome. */
@RestController
@RequiredArgsConstructor
public class MemberController {

    public record MemberResponse(UUID id, String username) {
        static MemberResponse from(User u) {
            return new MemberResponse(u.getId(), u.getUsername());
        }
    }

    private final UserRepository userRepository;
    private final CurrentTenant currentTenant;

    @GetMapping("/api/members")
    public PageResponse<MemberResponse> list(@RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        var pageable = Paging.of(page, size, Sort.by("username"));
        var members = userRepository.findAllByTenantIdAndEnabledTrue(currentTenant.require().getId(), pageable);
        return PageResponse.from(members, MemberResponse::from);
    }
}
