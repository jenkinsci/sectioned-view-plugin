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

import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.DescriptorExtensionList;
import hudson.ExtensionPoint;
import hudson.Util;
import hudson.model.BallColor;
import hudson.model.Describable;
import hudson.model.Descriptor;
import hudson.model.ItemGroup;
import hudson.model.Items;
import hudson.model.Job;
import hudson.model.Saveable;
import hudson.model.TopLevelItem;
import hudson.util.DescribableList;
import hudson.util.EnumConverter;
import hudson.views.ViewJobFilter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import jenkins.model.Jenkins;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.Stapler;
import org.springframework.security.access.AccessDeniedException;


public abstract class SectionedViewSection implements ExtensionPoint, Describable<SectionedViewSection> {

    public SectionedViewSection(String name, Width width, Positioning alignment) {
        this.name = name;
        this.width = width;
        this.alignment = alignment;
        determineCss();
        initJobFilters();
    }

    /**
     * List of job names. This is what gets serialized.
     */
    /*package*/ final SortedSet<String> jobNames = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
    /*package*/ DescribableList<ViewJobFilter, Descriptor<ViewJobFilter>> jobFilters;

    private String name;

    /**
     * Include regex string.
     */
    String includeRegex;
    
    /**
     * execute regex on all jobs
     */
    
    boolean executingRegexOnAllJobs;

    /**
     * Compiled include pattern from the includeRegex string.
     */
    transient Pattern includePattern;

    private Width width;

    private Positioning alignment;

    /**
     * Stored the other way round so that sections saved before this setting existed show the counts.
     */
    private boolean hideStatusCounts;

    transient String css;

    /**
     * Returns all the registered {@link SectionedViewSection} descriptors.
     */
    public static DescriptorExtensionList<SectionedViewSection, SectionedViewSectionDescriptor> all() {
        return Jenkins.get().<SectionedViewSection, SectionedViewSectionDescriptor>getDescriptorList(SectionedViewSection.class);
    }

    public @NonNull String getName() {
        return name == null ? "" : name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getIncludeRegex() {
        return includeRegex;
    }

    public void setIncludeRegex(String regex) throws PatternSyntaxException {
        includeRegex = Util.fixEmpty(regex);
        includePattern = includeRegex == null ? null : Pattern.compile(includeRegex);
    }

    public boolean isExecutingRegexOnAllJobs() {
        return executingRegexOnAllJobs;
    }
    
    public void setExecutingRegexOnAllJobs(boolean value) {
        this.executingRegexOnAllJobs = value;
    }
    
    public Iterable<ViewJobFilter> getJobFilters() {
        return jobFilters;
    }

    /**
     * @deprecated use {@link SectionedViewSectionDescriptor#hasJobFilterExtensions()} instead
     */
    @Deprecated
    public boolean hasJobFilterExtensions() {
        return getDescriptor().hasJobFilterExtensions();
    }

    public Width getWidth() {
        return width;
    }

    public void setWidth(Width width) {
        this.width = width;
    }

    public Positioning getAlignment() {
        return alignment;
    }

    public void setAlignment(Positioning alignment) {
        this.alignment = alignment;
    }

    /**
     * Whether the heading shows how many jobs have each status.
     */
    public boolean isShowStatusCounts() {
        return !hideStatusCounts;
    }

    @DataBoundSetter
    public void setShowStatusCounts(boolean showStatusCounts) {
        this.hideStatusCounts = !showStatusCounts;
    }

    public boolean contains(TopLevelItem item, ItemGroup<? extends TopLevelItem> itemGroup) {
        return jobNames.contains(item.getRelativeNameFrom(itemGroup));
    }

    public Set<String> getJobNames() {
        return Collections.unmodifiableSet(jobNames);
    }

    public void setJobNames(Collection<String> jobNames) {
        this.jobNames.clear();
        this.jobNames.addAll(jobNames);
    }

    protected Object readResolve() {
        if (includeRegex != null)
            setIncludeRegex(includeRegex);
        determineCss();
        initJobFilters();
        return this;
    }

    private void determineCss() {
        // both are optional in JCasC and missing from old configurations
        if (width == null)
            width = Width.FULL;
        if (alignment == null)
            alignment = Positioning.CENTER;

        final StringBuffer css = new StringBuffer();

        css.append(alignment.getCss());
        if (width == Width.THIRD && alignment == Positioning.CENTER) {
            css.append("width: 34%; "); // the center part takes 34% so 33% + 34% + 33% = 100%
        }
        else {
            css.append(width.getCss());
        }
        if (width == Width.FULL) {
            css.append("clear: both; ");
        } else if (alignment == Positioning.LEFT) {
            css.append("clear: left; ");
        } else if (alignment == Positioning.RIGHT || alignment == Positioning.CENTER) {
            css.append("clear: right; ");
        }
        this.css = css.toString();
    }

    public Collection<TopLevelItem> getItems(ItemGroup<? extends TopLevelItem> itemGroup) {
        SortedSet<String> names = new TreeSet<String>(jobNames);

        Collection<? extends TopLevelItem> topLevelItems = null;
        if(executingRegexOnAllJobs) {
            topLevelItems = Items.getAllItems(itemGroup, TopLevelItem.class);
        } else {
            topLevelItems = itemGroup.getItems();
        }
        
        if (includePattern != null) {
            for (TopLevelItem item : topLevelItems) {
                String itemName = item.getRelativeNameFrom(itemGroup);
                if (includePattern.matcher(itemName).matches()) {
                    names.add(itemName);
                }
            }
        }

        List<TopLevelItem> items = new ArrayList<TopLevelItem>(names.size());
        for (String n : names) {
            try {
                TopLevelItem item = Jenkins.get().getItem(n, itemGroup, TopLevelItem.class);
                if (item != null)
                    items.add(item);
            } catch (AccessDeniedException e) {
                // the user may discover this item but not read it: leave it out, as core's ListView does
            }
        }

        // check the filters
        Iterable<ViewJobFilter> jobFilters = getJobFilters();
        List<TopLevelItem> allItems = new ArrayList<TopLevelItem>(topLevelItems);
        for (ViewJobFilter jobFilter: jobFilters) {
            items = jobFilter.filter(items, allItems, null);
        }
        return items;
    }

    /**
     * How many of the items have each status, worst first. Items without a status, such as folders, are left out.
     */
    public Map<BallColor, Integer> countByStatus(Collection<TopLevelItem> items) {
        Map<BallColor, Integer> counts = new EnumMap<>(BallColor.class);
        for (TopLevelItem item : items) {
            if (item instanceof Job) {
                counts.merge(((Job<?, ?>) item).getIconColor().noAnime(), 1, Integer::sum);
            }
        }
        return counts;
    }

    protected void initJobFilters() {
        if (jobFilters != null) {
            return;
        }
        ArrayList<ViewJobFilter> r = new ArrayList<ViewJobFilter>();
        jobFilters = new DescribableList<ViewJobFilter, Descriptor<ViewJobFilter>>(Saveable.NOOP, r);
    }

    public SectionedViewSectionDescriptor getDescriptor() {
        return (SectionedViewSectionDescriptor)Jenkins.get().getDescriptor(getClass());
    }

    public String getCss() {
        return css;
    }

    /**
     * Constants that control how a Section is positioned.
     */
    public enum Positioning {
        CENTER("Center", "margin-left: auto; margin-right: auto; float: left;"),
        LEFT("Left", "float: left; "),
        RIGHT("Right", "float: right; ");

        private final String description;

        private final String css;

        public String getDescription() {
            return description;
        }

        public String getCss() {
            return css;
        }

        public String getName() {
            return name();
        }

        Positioning(String description, String css) {
            this.description = description;
            this.css = css;
        }

        static {
            Stapler.CONVERT_UTILS.register(new EnumConverter(), Positioning.class);
        }
    }

    /**
     * Constants that control how a Section is floated.
     */
    public enum Width {
        FULL("Full", 100, "width: 100%; "),
        HALF("1/2", 50, "width: 50%; "),
        THIRD("1/3", 33, "width: 33%; "),
        TWO_THIRDS("2/3", 66, "width: 66%; ");

        private final String description;

        private final String css;

        private final int percent;

        public String getDescription() {
            return description;
        }

        public String getCss() {
            return css;
        }

        public int getPercent() {
            return percent;
        }

        public String getName() {
            return name();
        }

        Width(String description, int percent, String css) {
            this.description = description;
            this.percent = percent;
            this.css = css;
        }

        static {
            Stapler.CONVERT_UTILS.register(new EnumConverter(), Width.class);
        }
    }
}
