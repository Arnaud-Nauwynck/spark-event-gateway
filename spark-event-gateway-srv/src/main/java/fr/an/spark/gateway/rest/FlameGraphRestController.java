package fr.an.spark.gateway.rest;

import fr.an.spark.gateway.dto.flamegraph.FlameGraphCreateDTO;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphDetailDTO;
import fr.an.spark.gateway.dto.flamegraph.FlameGraphSummaryDTO;
import fr.an.spark.gateway.flamegraph.FlameGraphTrackerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = "/api/flame-graphs")
@RequiredArgsConstructor
@Slf4j
public class FlameGraphRestController {

    private final FlameGraphTrackerService flameGraphTrackerService;

    @PostMapping
    public FlameGraphSummaryDTO create(@RequestBody FlameGraphCreateDTO req) {
        return flameGraphTrackerService.create(req);
    }

    @GetMapping
    public List<FlameGraphSummaryDTO> listSummaries() {
        return flameGraphTrackerService.listSummaries();
    }

    @GetMapping(path = "/{name}")
    public FlameGraphDetailDTO getDetail(@PathVariable("name") String name) {
        return flameGraphTrackerService.getDetail(name);
    }

    @PostMapping(path = "/{name}/start")
    public FlameGraphSummaryDTO start(@PathVariable("name") String name) {
        return flameGraphTrackerService.start(name);
    }

    @PostMapping(path = "/{name}/suspend")
    public FlameGraphSummaryDTO suspend(@PathVariable("name") String name) {
        return flameGraphTrackerService.suspend(name);
    }

    @DeleteMapping(path = "/{name}")
    public void delete(@PathVariable("name") String name) {
        flameGraphTrackerService.delete(name);
    }

}
