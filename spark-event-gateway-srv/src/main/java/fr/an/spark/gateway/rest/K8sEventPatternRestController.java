package fr.an.spark.gateway.rest;

import fr.an.spark.gateway.dto.k8seventpattern.K8sEventMatchRequestDTO;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventPatternCreateDTO;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventPatternDTO;
import fr.an.spark.gateway.dto.k8seventpattern.K8sEventPatternMatchDTO;
import fr.an.spark.gateway.k8seventpattern.K8sEventPatternService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = "/api/k8s-event-patterns")
@RequiredArgsConstructor
public class K8sEventPatternRestController {

    private final K8sEventPatternService k8sEventPatternService;

    @GetMapping
    public List<K8sEventPatternDTO> list() {
        return k8sEventPatternService.list();
    }

    @GetMapping(path = "/{id}")
    public K8sEventPatternDTO get(@PathVariable("id") String id) {
        return k8sEventPatternService.get(id);
    }

    @PostMapping
    public K8sEventPatternDTO create(@RequestBody K8sEventPatternCreateDTO req) {
        return k8sEventPatternService.create(req);
    }

    @PutMapping(path = "/{id}")
    public K8sEventPatternDTO update(@PathVariable("id") String id, @RequestBody K8sEventPatternCreateDTO req) {
        return k8sEventPatternService.update(id, req);
    }

    @DeleteMapping(path = "/{id}")
    public void delete(@PathVariable("id") String id) {
        k8sEventPatternService.delete(id);
    }

    /** Classifies an arbitrary list of k8s Events against all persisted patterns - used by the UI to annotate event lists. */
    @PostMapping(path = "/classify")
    public List<K8sEventPatternMatchDTO> classify(@RequestBody List<K8sEventMatchRequestDTO> reqs) {
        return k8sEventPatternService.classify(reqs);
    }

}
