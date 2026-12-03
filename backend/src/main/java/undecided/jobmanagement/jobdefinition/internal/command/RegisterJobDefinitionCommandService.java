package undecided.jobmanagement.jobdefinition.internal.command;
import java.time.Clock;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import undecided.jobmanagement.jobdefinition.internal.repository.JobDefinitionRepository;
import undecided.jobmanagement.jobdefinition.spi.jobdefinition.ExecutionConstraint;
import undecided.jobmanagement.jobdefinition.spi.jobdefinition.JobCode;
import undecided.jobmanagement.jobdefinition.spi.jobdefinition.JobDefinition;
import undecided.jobmanagement.jobdefinition.spi.jobdefinition.JobVersion;
import undecided.jobmanagement.jobdefinition.spi.jobdefinition.ParameterSpec;
import undecided.jobmanagement.jobdefinition.spi.jobdefinition.command.RegisterJobDefinitionCommand;
import undecided.jobmanagement.jobdefinition.spi.jobdefinition.dto.JobDefinitionDTO;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

import java.time.LocalDateTime;

@RequiredArgsConstructor
@Service
public class RegisterJobDefinitionCommandService implements RegisterJobDefinitionCommand {

  private final JobDefinitionRepository jobDefinitionRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final Clock clock;

  @Override
  public void register(JobDefinitionDTO jobDefinitionDTO) {
    JobDefinition jobDefinition = new JobDefinition();
    jobDefinition.setId(SnowflakeId.of(snowflakeIdGenerator.nextId()));
    jobDefinition.setJobCode(JobCode.of(jobDefinitionDTO.getJobCode()));
    String version = jobDefinitionDTO.getVersion();
    if (version == null) {
      throw new IllegalArgumentException("JobVersion cannot be null");
    }
    jobDefinition.setVersion(JobVersion.of(version));
    String parameterSpec = jobDefinitionDTO.getParameterSpec();
    if (parameterSpec == null) {
      throw new IllegalArgumentException("ParameterSpec cannot be null");
    }
    jobDefinition.setParameterSpec(ParameterSpec.of(parameterSpec));
    jobDefinition.setExecutionConstraint(
        ExecutionConstraint.of(
            jobDefinitionDTO.getMaxConcurrentExecutions(),
            jobDefinitionDTO.getTimeoutSeconds()));
    jobDefinition.setIsActive(true);
    jobDefinition.setCreatedAt(LocalDateTime.now(clock));
    jobDefinition.setCreatedBy(jobDefinitionDTO.getCreatedBy());
    
    jobDefinitionRepository.save(jobDefinition);
  }
}
