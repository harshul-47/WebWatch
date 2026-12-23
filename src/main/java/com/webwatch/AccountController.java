package com.webwatch;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class AccountController {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    public AccountController(JdbcTemplate db, PasswordEncoder encoder) { this.db=db; this.encoder=encoder; }
    record Registration(String email,String password) {}
    @GetMapping("/csrf") Map<String,String> csrf(CsrfToken token) {
        return Map.of("headerName",token.getHeaderName(),"token",token.getToken());
    }
    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    void register(@RequestBody Registration r) {
        String email=r.email()==null?"":r.email().trim().toLowerCase(Locale.ROOT);
        if(email.length()>254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$") ||
            r.password()==null || r.password().length()<12 || r.password().getBytes(StandardCharsets.UTF_8).length>72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid email or password (12 characters minimum, 72 bytes maximum)");
        try { db.update("INSERT INTO app_user(email,password_hash) VALUES (?,?)",email,encoder.encode(r.password())); }
        catch(DuplicateKeyException ex) { throw new ResponseStatusException(HttpStatus.CONFLICT,"Account unavailable"); }
    }
    @GetMapping("/me") Map<String,String> me(java.security.Principal principal) { return Map.of("email",principal.getName()); }
}
