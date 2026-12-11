package com.milo.controller;

import com.milo.config.security.AuthContext;
import com.milo.dto.auth.AuthResponse;
import com.milo.dto.auth.LoginRequest;
import com.milo.dto.auth.RegistroClienteRequest;
import com.milo.dto.auth.UsuarioResponse;
import com.milo.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AuthContext authContext;

    /** Público. Login único para OWNER, ADMIN, EMPLEADO y CLIENTE. */
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /** Público. Alta de cliente con consentimiento Ley 25.326; devuelve el token ya emitido. */
    @PostMapping("/registro-cliente")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse registrarCliente(@Valid @RequestBody RegistroClienteRequest request) {
        return authService.registrarCliente(request);
    }

    /** Cualquier rol autenticado. */
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public UsuarioResponse me() {
        return authService.obtenerPerfil(authContext.usuarioActual());
    }
}
