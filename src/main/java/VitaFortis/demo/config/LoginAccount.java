package VitaFortis.demo.config;

import VitaFortis.demo.v1.dto.Usuario.UsuarioResponseDto;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.List;

/** Carries the already loaded response through authentication, then discards it. */
public final class LoginAccount extends User {
    private transient UsuarioResponseDto response;

    public LoginAccount(String email, String password, String role, UsuarioResponseDto response) {
        super(email, password, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        this.response = response;
    }

    public UsuarioResponseDto consumeResponse() {
        var result = response;
        response = null;
        return result;
    }
}
