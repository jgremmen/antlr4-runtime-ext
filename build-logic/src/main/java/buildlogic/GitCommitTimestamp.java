/*
 * Copyright 2026 Jeroen Gremmen
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package buildlogic;

import org.gradle.api.GradleException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.ValueSource;
import org.gradle.api.provider.ValueSourceParameters;
import org.gradle.process.ExecOperations;

import javax.inject.Inject;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;


/**
 * Provides the committer timestamp of the last commit, formatted as {@code yyyy-MM-dd HH:mm:ss Z} in the commit's own
 * time zone, so the value is the same for every build of the same commit.
 * <p>
 * The value is absent if git is not installed, the working directory is not a git repository or the repository has no
 * commits yet. This allows the build to run in environments without git, such as some CI containers.
 */
public abstract class GitCommitTimestamp implements ValueSource<String,GitCommitTimestamp.Parameters>
{
  public interface Parameters extends ValueSourceParameters
  {
    /**
     * Returns the directory in which git is run.
     *
     * @return  the working directory property
     */
    DirectoryProperty getWorkingDirectory();
  }


  @Inject
  protected abstract ExecOperations getExecOperations();


  /**
   * Returns the commit timestamp.
   *
   * @return  the timestamp of the last commit, or {@code null} if it cannot be determined
   */
  @Override
  public String obtain()
  {
    var output = new ByteArrayOutputStream();

    try {
      var result = getExecOperations().exec(spec -> {
        spec.commandLine("git", "log", "-1", "--format=%cd", "--date=format:%Y-%m-%d %H:%M:%S %z");
        spec.workingDir(getParameters().getWorkingDirectory().get().getAsFile());
        spec.setStandardOutput(output);
        spec.setErrorOutput(OutputStream.nullOutputStream());
        spec.setIgnoreExitValue(true);
      });

      if (result.getExitValue() != 0)
        return null;  // not a git repository or no commits
    } catch(GradleException ex) {
      return null;  // git is not installed
    }

    var timestamp = output.toString(UTF_8).trim();
    return timestamp.isEmpty() ? null : timestamp;
  }
}
