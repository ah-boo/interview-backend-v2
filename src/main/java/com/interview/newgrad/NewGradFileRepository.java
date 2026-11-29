package com.interview.newgrad;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NewGradFileRepository extends JpaRepository<NewGradFile, Long> {

    Optional<NewGradFile> findByKind(String kind);

    /** 그 종류의 줄을 잠그고 읽는다(트랜잭션이 끝날 때까지 다른 요청은 같은 줄을 잠그지 못하고 기다린다). 늘 같은 순서로 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from NewGradFile f where f.kind in :kinds order by f.kind")
    List<NewGradFile> lockByKinds(@Param("kinds") Collection<String> kinds);
}
