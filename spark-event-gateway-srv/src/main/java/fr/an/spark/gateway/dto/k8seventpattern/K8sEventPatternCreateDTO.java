package fr.an.spark.gateway.dto.k8seventpattern;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@NoArgsConstructor @AllArgsConstructor
public class K8sEventPatternCreateDTO {

    public String name;

    public String typeRegex;

    public String reasonRegex;

    public String messageRegex;

    public String involvedObjectKindRegex;

    public String involvedObjectNameRegex;

    public String labelKeyRegex;

    public String labelValueRegex;

    public String userComment;

    public String userCategory;

    public String userSeverity;

    public boolean canIgnoreEvent;

}
