package VitaFortis.demo.v1.repository;

import VitaFortis.demo.v1.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario,Long> {

    Optional<Usuario> findByEmail(String email);
    interface EstadoSessao {
        boolean getAtivo();
        VitaFortis.demo.v1.enums.TipoUsuario getTipo();
    }
    @org.springframework.data.jpa.repository.Query("select u.ativo as ativo, u.tipo as tipo from Usuario u where u.email = :email")
    Optional<EstadoSessao> consultarEstadoSessao(String email);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> findParaAtualizacao(Long id);
    boolean existsByEmail(String email);
    boolean existsByCpf(String cpf);
    boolean existsByCpfAndIdNot(String cpf, Long id);
}
