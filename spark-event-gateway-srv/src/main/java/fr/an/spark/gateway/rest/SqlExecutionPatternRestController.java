package fr.an.spark.gateway.rest;

import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionMatchRequestDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionOccurrenceDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternCreateDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternDTO;
import fr.an.spark.gateway.dto.sqlpattern.SqlExecutionPatternMatchDTO;
import fr.an.spark.gateway.sqlpattern.SqlExecutionPatternService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping(path = "/api/sql-execution-patterns")
@RequiredArgsConstructor
public class SqlExecutionPatternRestController {

    private final SqlExecutionPatternService sqlExecutionPatternService;

    @GetMapping
    public List<SqlExecutionPatternDTO> list() {
        return sqlExecutionPatternService.list();
    }

    @GetMapping(path = "/{id}")
    public SqlExecutionPatternDTO get(@PathVariable("id") String id) {
        return sqlExecutionPatternService.get(id);
    }

    @PostMapping
    public SqlExecutionPatternDTO create(@RequestBody SqlExecutionPatternCreateDTO req) {
        return sqlExecutionPatternService.create(req);
    }

    @PutMapping(path = "/{id}")
    public SqlExecutionPatternDTO update(@PathVariable("id") String id, @RequestBody SqlExecutionPatternCreateDTO req) {
        return sqlExecutionPatternService.update(id, req);
    }

    @DeleteMapping(path = "/{id}")
    public void delete(@PathVariable("id") String id) {
        sqlExecutionPatternService.delete(id);
    }

    /** Classifies an arbitrary list of SQL executions against all persisted patterns - used by the UI to annotate SQL exec lists. */
    @PostMapping(path = "/classify")
    public List<SqlExecutionPatternMatchDTO> classify(@RequestBody List<SqlExecutionMatchRequestDTO> reqs) {
        return sqlExecutionPatternService.classify(reqs);
    }

    /** Searches persisted day-partitioned app summaries in [fromDay,toDay] (optionally scoped to one cluster) for occurrences matching this pattern. */
    @GetMapping(path = "/{id}/occurrences")
    public List<SqlExecutionOccurrenceDTO> searchOccurrences(
            @PathVariable("id") String id,
            @RequestParam(name = "fromDay") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDay,
            @RequestParam(name = "toDay") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDay,
            @RequestParam(name = "clusterName", required = false) String clusterName) {
        return sqlExecutionPatternService.searchOccurrences(id, fromDay, toDay, clusterName);
    }

}
