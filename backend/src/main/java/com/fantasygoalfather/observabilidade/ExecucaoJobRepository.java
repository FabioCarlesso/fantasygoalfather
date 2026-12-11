package com.fantasygoalfather.observabilidade;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ExecucaoJobRepository extends JpaRepository<ExecucaoJob, Long> {

    Optional<ExecucaoJob> findFirstByJobOrderByInicioDescIdDesc(String job);

    List<ExecucaoJob> findTop20ByOrderByInicioDescIdDesc();

    List<ExecucaoJob> findTop20ByStatusOrderByInicioDescIdDesc(ExecucaoJob.Status status);

    @Query("select distinct e.job from ExecucaoJob e")
    List<String> jobsConhecidos();
}
