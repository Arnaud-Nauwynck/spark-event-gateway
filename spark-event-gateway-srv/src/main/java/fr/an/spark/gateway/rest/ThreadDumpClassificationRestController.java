package fr.an.spark.gateway.rest;

import fr.an.spark.gateway.dto.executor.ThreadDumpDTO;
import fr.an.spark.gateway.dto.threadclassification.ThreadDumpClassificationCreateDTO;
import fr.an.spark.gateway.dto.threadclassification.ThreadDumpClassificationMatchDTO;
import fr.an.spark.gateway.dto.threadclassification.ThreadDumpClassificationRuleDTO;
import fr.an.spark.gateway.threadclassification.ThreadDumpClassificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = "/api/thread-dump-classifications")
@RequiredArgsConstructor
public class ThreadDumpClassificationRestController {

    private final ThreadDumpClassificationService classificationService;

    @GetMapping
    public List<ThreadDumpClassificationRuleDTO> list() {
        return classificationService.list();
    }

    @GetMapping(path = "/{id}")
    public ThreadDumpClassificationRuleDTO get(@PathVariable("id") String id) {
        return classificationService.get(id);
    }

    @PostMapping
    public ThreadDumpClassificationRuleDTO create(@RequestBody ThreadDumpClassificationCreateDTO req) {
        return classificationService.create(req);
    }

    @PutMapping(path = "/{id}")
    public ThreadDumpClassificationRuleDTO update(@PathVariable("id") String id, @RequestBody ThreadDumpClassificationCreateDTO req) {
        return classificationService.update(id, req);
    }

    @DeleteMapping(path = "/{id}")
    public void delete(@PathVariable("id") String id) {
        classificationService.delete(id);
    }

    /** Classifies an arbitrary list of thread dumps against all persisted rules - used by the UI to preview/apply rules on a live thread dump. */
    @PostMapping(path = "/classify")
    public List<ThreadDumpClassificationMatchDTO> classify(@RequestBody List<ThreadDumpDTO> threads) {
        return classificationService.classify(threads);
    }

}
