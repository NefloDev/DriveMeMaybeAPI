package neflo.dev.user.infrastructure.persistence;

import neflo.dev.user.domain.RefreshTokenModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshTokenModel, UUID> {

    @Query("select r from RefreshTokenModel r where r.user.id = :id")
    Optional<RefreshTokenModel> findByUserId(@Param("id") UUID id);

    @Query("select r from RefreshTokenModel r where r.user.id = :id")
    List<RefreshTokenModel> findAllByUserId(@Param("id") UUID id);
}
