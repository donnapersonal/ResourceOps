package com.resourceops.auth.service;

import com.resourceops.auth.dto.LoginRequest;
import com.resourceops.auth.dto.LoginResponse;
import com.resourceops.auth.jwt.JwtService;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.user.entity.UserAccount;
import com.resourceops.user.repository.UserAccountRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserAccountRepository userAccountRepository;
    private final JwtService jwtService;

    public AuthService(AuthenticationManager authenticationManager, UserAccountRepository userAccountRepository, JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.userAccountRepository = userAccountRepository;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        } catch (BadCredentialsException ex) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Invalid email or password");
        }

        UserAccount user = userAccountRepository.findByEmail(request.email())
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Invalid email or password"));
        var token = jwtService.issue(user);
        Long teamId = user.getTeam() == null ? null : user.getTeam().getId();
        String teamName = user.getTeam() == null ? null : user.getTeam().getName();
        return new LoginResponse(
                token.token(),
                "Bearer",
                token.expiresAt(),
                new LoginResponse.UserSummary(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole(), teamId, teamName)
        );
    }
}
