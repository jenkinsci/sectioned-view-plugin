/*
 * The MIT License
 *
 * Copyright (c) 2009-2011, Timothy Bingaman
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package hudson.plugins.sectioned_view;

import hudson.Extension;
import hudson.model.Descriptor;
import hudson.model.HealthReport;
import hudson.model.ModifiableItemGroup;
import jenkins.model.Jenkins;
import hudson.model.Item;
import hudson.model.ItemGroup;
import hudson.model.Items;
import hudson.model.Job;
import hudson.model.Result;
import hudson.model.Run;
import hudson.model.Saveable;
import hudson.model.TopLevelItem;
import hudson.model.View;
import hudson.model.ViewDescriptor;
import hudson.model.ViewGroup;
import hudson.model.Descriptor.FormException;
import hudson.model.listeners.ItemListener;
import hudson.security.ACL;
import hudson.security.ACLContext;
import hudson.util.DescribableList;

import java.io.IOException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.servlet.ServletException;

import org.kohsuke.stapler.DataBoundConstructor;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.StaplerRequest2;
import org.kohsuke.stapler.StaplerResponse2;

public class SectionedView extends View {

	private DescribableList<SectionedViewSection, Descriptor<SectionedViewSection>> sections;

	/** Stored the other way round so that views saved before this setting existed stack their sections. */
	private boolean keepSideBySide;

	/**
	 * Whether sections that are next to each other are placed below each other when the window is narrow.
	 */
	public boolean isStackWhenNarrow() {
		return !keepSideBySide;
	}

	@DataBoundSetter
	public void setStackWhenNarrow(boolean stackWhenNarrow) {
		this.keepSideBySide = !stackWhenNarrow;
	}

	public Iterable<SectionedViewSection> getSections() {
		return sections;
	}

	public void setSections(List<? extends SectionedViewSection> sections) {
		this.sections.clear();
		this.sections.addAll(sections);
	}

	/**
	 * HTML ids of the sections, in display order, so that a URL like {@code view/Nightly/#section-tests}
	 * jumps to a section.
	 */
	public List<String> getSectionAnchors() {
		List<String> names = new ArrayList<String>();
		for (SectionedViewSection section : sections) {
			names.add(section.getName());
		}
		return anchorsFor(names);
	}

	/**
	 * Builds an id from each name: markup dropped, letters and digits kept, the rest collapsed to dashes,
	 * prefixed so it cannot clash with ids Jenkins itself uses. Unnamed sections get their position,
	 * repeated names get a counter.
	 */
	static List<String> anchorsFor(List<String> names) {
		Set<String> used = new HashSet<String>();
		List<String> anchors = new ArrayList<String>(names.size());
		for (int i = 0; i < names.size(); i++) {
			String slug = names.get(i).replaceAll("<[^>]*>", "")
					.replaceAll("[^\\p{L}\\p{N}]+", "-")
					.replaceAll("^-|-$", "")
					.toLowerCase(Locale.ROOT);
			String base = "section-" + (slug.isEmpty() ? String.valueOf(i + 1) : slug);
			String anchor = base;
			for (int n = 2; !used.add(anchor); n++) {
				anchor = base + "-" + n;
			}
			anchors.add(anchor);
		}
		return anchors;
	}

	@DataBoundConstructor
	public SectionedView(String name) {
		super(name);
		initSections();
	}

	private void initSections() {
		if (sections != null) {
			// already persisted
			return;
		}

		sections = new DescribableList<SectionedViewSection, Descriptor<SectionedViewSection>>(
				Saveable.NOOP);
	}

	public static Collection<Job> sortJobs(Collection<Job> jobs) {
		TreeSet<Job> set = new TreeSet<Job>(new JobComparator());
		if (jobs != null) {
			set.addAll(jobs);
		}
		return set;
	}

	public static boolean isBuilding(Job job) {
		Run lastBuild = job.getLastBuild();
		return lastBuild != null
				&& (lastBuild.isLogUpdated() || lastBuild.isBuilding());
	}

	private static final class JobComparator implements Comparator<Job>, Serializable {

		private static final long serialVersionUID = 6388545755407223000L;

		public int compare(Job o1, Job o2) {
			// first compare by status
			Result r1 = getResult(o1);
			Result r2 = getResult(o2);
			if (r1 != null && r2 != null) {
				if (r1.isBetterThan(r2)) {
					return 1;
				} else if (r1.isWorseThan(r2)) {
					return -1;
				}
			}

			HealthReport h1 = o1.getBuildHealth();
			HealthReport h2 = o2.getBuildHealth();
			if (h1 != null && h2 != null) {
				// second compare by stability
				int health = h1.compareTo(h2);
				if (health != 0) {
					return health;
				}
			}

			// finally compare by name
			return o1.getName().compareTo(o2.getName());
		}
	}

	public static Result getResult(Job job) {
		Run lastBuild = job.getLastBuild();
		while (lastBuild != null
				&& (lastBuild.hasntStartedYet() || lastBuild.isBuilding() || lastBuild
						.isLogUpdated())) {
			lastBuild = lastBuild.getPreviousBuild();
		}
		if (lastBuild != null) {
			return lastBuild.getResult();
		} else {
			return Result.NOT_BUILT;
		}
	}

	/**
	 * Handles the configuration submission.
	 * 
	 * Load view-specific properties here.
	 */
	@Override
	protected void submit(StaplerRequest2 req) throws ServletException, FormException {
		initSections();
		setStackWhenNarrow(req.getSubmittedForm().optBoolean("stackWhenNarrow", isStackWhenNarrow()));
		try {
            sections.rebuildHetero(req, req.getSubmittedForm(), Jenkins
            		.get().<SectionedViewSection, Descriptor<SectionedViewSection>>getDescriptorList(SectionedViewSection.class),
            		"sections");
        } catch (IOException e) {
            throw new FormException("Error rebuilding list of sections.", e, "sections");
        }
	}

	@Extension
	public static final class DescriptorImpl extends ViewDescriptor {

		@Override
		public String getDisplayName() {
			return "Sectioned View";
		}
	}

	@Override
	public boolean contains(TopLevelItem item) {
		return getItems().contains(item);
	}

	@Override
	public Item doCreateItem(StaplerRequest2 req, StaplerResponse2 rsp)
			throws IOException, ServletException {
		ItemGroup<? extends TopLevelItem> group = getOwner().getItemGroup();
		if (group instanceof ModifiableItemGroup) {
			return ((ModifiableItemGroup<? extends TopLevelItem>) group).doCreateItem(req, rsp);
		}
		return null;
	}

	@Override
	public Collection<TopLevelItem> getItems() {
		// a job may be in several sections
		Set<TopLevelItem> items = new LinkedHashSet<TopLevelItem>();

		for (SectionedViewSection section : sections) {
		    items.addAll(section.getItems(getOwnerItemGroup()));
		}

		return new ArrayList<TopLevelItem>(items);
	}

	/**
	 * Applies the change to every job name in every section.
	 *
	 * @param change maps a job name to its new name, or to null to drop it
	 * @return whether any name changed
	 */
	private synchronized boolean updateJobNames(BiFunction<String, ItemGroup<?>, String> change) {
		ItemGroup<?> group = getOwner().getItemGroup();
		boolean changed = false;
		for (SectionedViewSection section : sections) {
			List<String> oldNames = new ArrayList<String>(section.jobNames);
			List<String> newNames = new ArrayList<String>();
			for (String oldName : oldNames) {
				String newName = change.apply(oldName, group);
				if (newName != null) {
					newNames.add(newName);
				}
			}
			if (!newNames.equals(oldNames)) {
				section.setJobNames(newNames);
				changed = true;
			}
		}
		return changed;
	}

	/**
	 * Keeps the job names of all sectioned views up to date when jobs or their folders are renamed, moved
	 * or deleted, as core does for ListView.
	 */
	@Extension
	public static final class Listener extends ItemListener {

		private static final Logger LOGGER = Logger.getLogger(Listener.class.getName());

		@Override
		public void onLocationChanged(Item item, String oldFullName, String newFullName) {
			updateAllViews((name, group) ->
					Items.computeRelativeNamesAfterRenaming(oldFullName, newFullName, name, group));
		}

		@Override
		public void onDeleted(Item item) {
			updateAllViews((name, group) ->
					name.equalsIgnoreCase(item.getRelativeNameFrom(group)) ? null : name);
		}

		private static void updateAllViews(BiFunction<String, ItemGroup<?>, String> change) {
			try (ACLContext ignored = ACL.as2(ACL.SYSTEM2)) {
				Jenkins jenkins = Jenkins.get();
				updateViews(jenkins, change);
				for (Item item : jenkins.allItems()) {
					if (item instanceof ViewGroup) {
						updateViews((ViewGroup) item, change);
					}
				}
			}
		}

		private static void updateViews(ViewGroup owner, BiFunction<String, ItemGroup<?>, String> change) {
			for (View view : owner.getViews()) {
				if (view instanceof SectionedView && ((SectionedView) view).updateJobNames(change)) {
					try {
						view.save();
					} catch (IOException e) {
						LOGGER.log(Level.WARNING, "Failed to save view " + view.getViewName(), e);
					}
				}
				if (view instanceof ViewGroup) {
					updateViews((ViewGroup) view, change);
				}
			}
		}
	}
}
