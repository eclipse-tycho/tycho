/*******************************************************************************
 * Copyright (c) 2012 Sonatype Inc. and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Sonatype Inc. - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.extras.buildtimestamp.jgit;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.component.annotations.Component;
import org.codehaus.plexus.component.annotations.Requirement;
import org.codehaus.plexus.logging.Logger;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.codehaus.plexus.util.xml.Xpp3DomBuilder;
import org.eclipse.jgit.api.Status;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.IndexDiff;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.submodule.SubmoduleWalk.IgnoreSubmoduleMode;
import org.eclipse.jgit.treewalk.FileTreeIterator;
import org.eclipse.jgit.treewalk.filter.AndTreeFilter;
import org.eclipse.jgit.treewalk.filter.TreeFilter;
import org.eclipse.tycho.build.BuildTimestampProvider;

/**
 * Build timestamp provider that returns date of the most recent git commit that
 * touches any file under project basedir. Because this timestamp provider is
 * meant to be used for reproducible builds, by default an exception is thrown
 * if <code>git status</code> is not clean (i.e. uncommitted changes are
 * detected).
 * <p/>
 * If uncommitted changes should be tolerated with a warning, configure
 * 
 * <pre>
 * &lt;jgit.dirtyWorkingTree&gt;warning&lt;/jgit.dirtyWorkingTree&gt;
 * </pre>
 * 
 * In this case, this timestamp provider will delegate to the default timestamp
 * provider which uses the current build timestamp.
 * <p/>
 * 
 * For additional flexibility, some files can be ignored using gitignore
 * patterns specified in &ltjgit.ignore> element of tycho-packaging-plugin
 * configuration block. Like in a .gitignore file each pattern is separated by a
 * newline (unix or windows style) or form-feed. Patterns with a slash at the
 * start or in the middle are matched from the repository root.
 * <p>
 * Further paths, e.g. sources the project's content is generated from, can be
 * listed one per line in &lt;jgit.additionalPaths&gt;. The timestamp then also
 * follows the last commit in these paths, and uncommitted changes in them are
 * handled per &lt;jgit.dirtyWorkingTree&gt; like those under the project basedir;
 * the &lt;jgit.ignore&gt; patterns apply to them as well. Relative entries are
 * resolved against the project basedir; each must exist in the project's
 * repository. Paths inside submodules are not supported.
 *
 * <pre>
 * &lt;jgit.additionalPaths&gt;../../web-sources&lt;/jgit.additionalPaths&gt;
 * </pre>
 *
 * <p>
 * Typical usage
 * 
 * <pre>
 * ...
 *       &lt;plugin&gt;
 *         &lt;groupId&gt;org.eclipse.tycho&lt;/groupId&gt;
 *         &lt;artifactId&gt;tycho-packaging-plugin&lt;/artifactId&gt;
 *         &lt;version&gt;${tycho-version}&lt;/version&gt;
 *         &lt;dependencies&gt;
 *           &lt;dependency&gt;
 *             &lt;groupId&gt;org.eclipse.tycho&lt;/groupId&gt;
 *             &lt;artifactId&gt;tycho-buildtimestamp-jgit&lt;/artifactId&gt;
 *             &lt;version&gt;${tycho-version}&lt;/version&gt;
 *           &lt;/dependency&gt;
 *         &lt;/dependencies&gt;
 *         &lt;configuration&gt;
 *           &lt;timestampProvider&gt;jgit&lt;/timestampProvider&gt;
 *           &lt;jgit.ignore>pom.xml&lt;/jgit.ignore>
 *         &lt;/configuration&gt;
 *       &lt;/plugin&gt;
 * ...
 * </pre>
 */
@Component(role = BuildTimestampProvider.class, hint = "jgit")
public class JGitBuildTimestampProvider implements BuildTimestampProvider {
	private static final String PARAMETER_JGIT_IGNORE = "jgit.ignore";

	private static final String PARAMETER_JGIT_DIRTY_WORKING_TREE = "jgit.dirtyWorkingTree";

	private static final String PARAMETER_JGIT_ADDITIONAL_PATHS = "jgit.additionalPaths";

	private static final Pattern LINE_DELIMITER = Pattern.compile("[\n\r\f]");

	@Requirement(hint = "default")
	private BuildTimestampProvider defaultTimestampProvider;

	@Requirement
	private Logger logger;

	private boolean quiet;

	private enum DirtyBehavior {

		ERROR, WARNING, IGNORE, FALLBACK;

		public static DirtyBehavior getDirtyWorkingTreeBehaviour(String value) {
			if (value != null && !value.isBlank()) {
				for (DirtyBehavior behavior : DirtyBehavior.values()) {
					if (behavior.name().equalsIgnoreCase(value)) {
						return behavior;
					}
				}
			}
			return ERROR;
		}
	}

	@Override
	public Date getTimestamp(MavenSession session, MavenProject project, MojoExecution execution)
			throws MojoExecutionException {
		FileRepositoryBuilder builder = new FileRepositoryBuilder() //
				.readEnvironment() //
				.findGitDir(project.getBasedir()) //
				.setMustExist(true);
		if (builder.getGitDir() == null) {
			throw new MojoExecutionException("No git repository found searching upwards from " + project.getBasedir());
		}
		try {
			try (Repository repository = builder.build()) {
				List<String> relPaths = new ArrayList<>();
				relPaths.add(getRelPath(repository, project.getBasedir()));
				for (File additionalPath : getAdditionalPaths(project, execution)) {
					if (!additionalPath.exists()) {
						throw new MojoExecutionException(
								PARAMETER_JGIT_ADDITIONAL_PATHS + " entry " + additionalPath + " does not exist");
					}
					relPaths.add(getRelPath(repository, additionalPath));
				}
				TreeFilter pathFilter = createPathFilter(relPaths, execution);
				ObjectId headId = repository.resolve(Constants.HEAD);
				if (headId == null) {
					String message = "Git repository without HEAD on " + project.getBasedir()
							+ ". You can make a first commit to solve that.";
					if (!quiet) {
						logger.warn(message);
						logger.warn("Fallback to default timestamp provider");
					}
					return defaultTimestampProvider.getTimestamp(session, project, execution);
				}
				DirtyBehavior dirtyBehaviour = DirtyBehavior
						.getDirtyWorkingTreeBehaviour(getDirtyBehaviorValue(execution));
				if (dirtyBehaviour != DirtyBehavior.IGNORE) {
					// 1. check if 'git status' is clean for relPath
					IndexDiff diff = new IndexDiff(repository, headId, new FileTreeIterator(repository));
					// Ignore all the submodules (together with the pathFilter this will ignore
					// changes done in not related submodules #480951)
					diff.setIgnoreSubmoduleMode(IgnoreSubmoduleMode.ALL);
					if (pathFilter != null) {
						diff.setFilter(pathFilter);
					}
					diff.diff();
					Status status = new Status(diff);
					if (!status.isClean()) {
						if (dirtyBehaviour == DirtyBehavior.FALLBACK) {
							return defaultTimestampProvider.getTimestamp(session, project, execution);
						}
						String message = "Working tree is dirty.\ngit status " + String.join(" ", relPaths) + ":\n"
								+ toGitStatusStyleOutput(diff);
						if (dirtyBehaviour == DirtyBehavior.WARNING) {
							if (!quiet) {
								logger.warn(message);
								logger.warn("Fallback to default timestamp provider");
							}
							return defaultTimestampProvider.getTimestamp(session, project, execution);
						} else {
							throw new MojoExecutionException(message + "\n"
									+ "You are trying to use tycho-buildtimestamp-jgit on a directory that has uncommitted changes (see details above)."
									+ "\nEither commit all changes/add files to .gitignore, or enable fallback to default timestamp provider by configuring "
									+ "\njgit.dirtyWorkingTree=warning for tycho-packaging-plugin");
						}
					}
				}
				// 2. get latest commit for relPath
				try (RevWalk walk = new RevWalk(repository)) {
					if (pathFilter != null) {
						walk.setTreeFilter(AndTreeFilter.create(pathFilter, TreeFilter.ANY_DIFF));
					}
					walk.markStart(walk.parseCommit(headId));
					walk.setRewriteParents(false);
					RevCommit commit = walk.next();
					// When dirtyBehaviour==ignore and no commit was ever done,
					// the commit is null, so we fallback to the defaultTimestampProvider
					if (commit == null) {
						logger.info(
								"Fallback to default timestamp provider, because no commit could be found for that project (Shared but not committed yet).");
						return defaultTimestampProvider.getTimestamp(session, project, execution);
					}
					return new Date(commit.getCommitTime() * 1000L);
				}
			}
		} catch (IOException e) {
			throw new MojoExecutionException("Could not determine git commit timestamp", e);
		}
	}

	private String getDirtyBehaviorValue(MojoExecution execution) {
		Xpp3Dom pluginConfiguration = getDom(execution);
		if (pluginConfiguration != null) {
			Xpp3Dom dirtyWorkingTreeDom = pluginConfiguration.getChild(PARAMETER_JGIT_DIRTY_WORKING_TREE);
			if (dirtyWorkingTreeDom != null) {
				String value = dirtyWorkingTreeDom.getValue();
				if (value != null) {
					return value.trim();
				}
			}
		}
		return System.getProperty(PARAMETER_JGIT_DIRTY_WORKING_TREE);
	}

	private static TreeFilter createPathFilter(List<String> relPaths, MojoExecution execution) {
		if (relPaths.contains("")) {
			// the repository root covers every other path
			return null;
		}
		return new PathFilter(relPaths, getIgnorePatterns(execution));
	}

	private static List<File> getAdditionalPaths(MavenProject project, MojoExecution execution) {
		Xpp3Dom pluginConfiguration = getDom(execution);
		Xpp3Dom additionalPathsDom = pluginConfiguration == null ? null
				: pluginConfiguration.getChild(PARAMETER_JGIT_ADDITIONAL_PATHS);
		if (additionalPathsDom == null) {
			return List.of();
		}
		return splitLines(additionalPathsDom.getValue()).stream().map(File::new) //
				.map(f -> f.isAbsolute() ? f : new File(project.getBasedir(), f.getPath())).toList();
	}

	private static List<String> getIgnorePatterns(MojoExecution execution) {
		Xpp3Dom pluginConfiguration = getDom(execution);
		if (pluginConfiguration == null) {
			return List.of();
		}
		Xpp3Dom ignoreDom = pluginConfiguration.getChild(PARAMETER_JGIT_IGNORE);
		if (ignoreDom == null) {
			return List.of();
		}
		return splitLines(ignoreDom.getValue());
	}

	private static List<String> splitLines(String value) {
		if (value == null) {
			return List.of();
		}
		return LINE_DELIMITER.splitAsStream(value).filter(line -> !line.isBlank()).map(String::strip).toList();
	}

	private static String getRelPath(Repository repository, File file) throws IOException {
		Path workTree = repository.getWorkTree().getCanonicalFile().toPath();
		// compared by name elements, so a sibling 'repo-other' does not count as inside 'repo'
		Path path = file.getCanonicalFile().toPath();
		if (!path.startsWith(workTree)) {
			throw new IOException(file + " is not in git repository working tree " + repository.getWorkTree());
		}
		// git stores paths unix-style
		return workTree.relativize(path).toString().replace(File.separatorChar, '/');
	}

	private static String toGitStatusStyleOutput(IndexDiff diff) {
		StringWriter sw = new StringWriter();
		PrintWriter pw = new PrintWriter(sw);
		List<String> toBeCommitted = new ArrayList<>(diff.getAdded());
		toBeCommitted.addAll(diff.getChanged());
		toBeCommitted.addAll(diff.getRemoved());
		if (!toBeCommitted.isEmpty()) {
			pw.println("Changes to be committed:");
			printList(pw, "\tnew file:    ", diff.getAdded());
			printList(pw, "\tmodified:    ", diff.getChanged());
			printList(pw, "\tdeleted:     ", diff.getRemoved());
		}
		List<String> notStaged = new ArrayList<>(diff.getModified());
		notStaged.addAll(diff.getMissing());
		if (!notStaged.isEmpty()) {
			pw.println();
			pw.println("Changes not staged for commit:");
			printList(pw, "\tmodified:    ", diff.getModified());
			printList(pw, "\tdeleted:     ", diff.getMissing());
		}
		if (!diff.getConflicting().isEmpty()) {
			pw.println();
			pw.println("Conflicting files:");
			printList(pw, "\tconflict:    ", diff.getConflicting());
		}
		if (!diff.getUntracked().isEmpty()) {
			pw.println();
			pw.println("Untracked files:");
			printList(pw, "\t", diff.getUntracked());
		}
		return sw.toString();
	}

	private static void printList(PrintWriter witer, String prefix, Set<String> files) {
		for (String file : files) {
			witer.println(prefix + file);
		}
	}

	@Override
	public void setQuiet(boolean quiet) {
		this.quiet = quiet;
	}

	private static Xpp3Dom getDom(MojoExecution execution) {
		Object config = execution.getPlugin().getConfiguration();
		if (config == null) {
			return null;
		}
		if (config instanceof Xpp3Dom xpp) {
			return xpp;
		}
		try {
			return Xpp3DomBuilder.build(new StringReader(String.valueOf(config)));
		} catch (Exception e) {
			throw new RuntimeException("can't get dom!", e);
		}
	}

}
