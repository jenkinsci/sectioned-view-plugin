package hudson.plugins.sectioned_view;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cloudbees.hudson.plugins.folder.Folder;
import hudson.model.FreeStyleProject;
import hudson.model.Items;
import hudson.model.ListView;
import hudson.model.View;
import hudson.model.ViewGroup;
import hudson.plugins.sectioned_view.SectionedViewSection.Positioning;
import hudson.plugins.sectioned_view.SectionedViewSection.Width;
import hudson.views.DefaultViewsTabBar;
import hudson.views.ViewsTabBar;
import java.net.URL;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import org.htmlunit.HttpMethod;
import org.htmlunit.WebRequest;
import org.htmlunit.html.HtmlForm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class SectionedViewItemsTest {

    private JenkinsRule j;

    @BeforeEach
    void beforeEach(JenkinsRule rule) {
        j = rule;
    }

    private static ListViewSection section(String... jobNames) {
        ListViewSection section = new ListViewSection("section", Width.FULL, Positioning.CENTER);
        section.setJobNames(Arrays.asList(jobNames));
        return section;
    }

    private SectionedView addView(SectionedViewSection... sections) throws Exception {
        SectionedView view = new SectionedView("sectioned");
        j.jenkins.addView(view);
        view.setSections(Arrays.asList(sections));
        view.save();
        return view;
    }

    private static SectionedView addView(Folder folder, SectionedViewSection... sections) throws Exception {
        SectionedView view = new SectionedView("sectioned");
        folder.addView(view);
        view.setSections(Arrays.asList(sections));
        view.save();
        return view;
    }

    @Test
    void jobNamesFollowRenames() throws Exception {
        Folder folder = j.jenkins.createProject(Folder.class, "folder");
        FreeStyleProject nested = folder.createProject(FreeStyleProject.class, "nested");
        FreeStyleProject top = j.createFreeStyleProject("top");
        ListViewSection section = section("folder/nested", "top", "unrelated");
        ListViewSection inFolder = section("nested");
        addView(section);
        addView(folder, inFolder);

        top.renameTo("top2");
        nested.renameTo("nested2");
        assertThat(section.getJobNames(), contains("folder/nested2", "top2", "unrelated"));
        assertThat(inFolder.getJobNames(), contains("nested2"));

        folder.renameTo("folder2");
        assertThat(section.getJobNames(), contains("folder2/nested2", "top2", "unrelated"));
        assertThat(inFolder.getJobNames(), contains("nested2"));
    }

    @Test
    void jobNamesInNestedViewsFollowRenames() throws Exception {
        FreeStyleProject job = j.createFreeStyleProject("job");
        ParentView parent = new ParentView();
        j.jenkins.addView(parent);
        ListViewSection section = section("job");
        parent.child.setSections(Arrays.asList(section));

        job.renameTo("job2");

        assertThat(section.getJobNames(), contains("job2"));
    }

    @Test
    void jobNamesFollowMovesAndAreSaved() throws Exception {
        Folder folder = j.jenkins.createProject(Folder.class, "folder");
        FreeStyleProject job = j.createFreeStyleProject("job");
        addView(section("job"));

        Items.move(job, folder);
        j.jenkins.reload();

        SectionedView view = (SectionedView) j.jenkins.getView("sectioned");
        assertThat(view.getSections().iterator().next().getJobNames(), contains("folder/job"));
    }

    @Test
    void deletedJobsAreForgotten() throws Exception {
        Folder folder = j.jenkins.createProject(Folder.class, "folder");
        FreeStyleProject nested = folder.createProject(FreeStyleProject.class, "nested");
        FreeStyleProject top = j.createFreeStyleProject("top");
        ListViewSection section = section("folder/nested", "top");
        addView(section);

        nested.delete();
        assertThat(section.getJobNames(), contains("top"));
        top.delete();
        assertThat(section.getJobNames(), empty());
    }

    @Test
    void newItemIsCreatedInTheFolderOfTheView() throws Exception {
        Folder folder = j.jenkins.createProject(Folder.class, "folder");
        SectionedView view = addView(folder, section());

        JenkinsRule.WebClient wc = j.createWebClient();
        WebRequest request = new WebRequest(
                new URL(j.getURL(), view.getUrl() + "createItem?name=created&mode=hudson.model.FreeStyleProject"),
                HttpMethod.POST);
        wc.addCrumb(request);
        wc.getPage(request);

        assertNotNull(folder.getItem("created"));
        assertNull(j.jenkins.getItem("created"));
    }

    @Test
    void jobInTwoSectionsIsListedOnce() throws Exception {
        FreeStyleProject job = j.createFreeStyleProject("job");
        assertThat(addView(section("job"), section("job")).getItems(), contains(job));
    }

    @Test
    void containsJobsIncludedByRegex() throws Exception {
        FreeStyleProject job = j.createFreeStyleProject("job");
        ListViewSection section = section();
        section.setIncludeRegex("j.*");
        assertTrue(addView(section).contains(job));
    }

    @Test
    void emptyRegexCanBeSaved() throws Exception {
        ListViewSection section = section();
        section.setIncludeRegex("j.*");
        SectionedView view = addView(section);

        HtmlForm form = j.createWebClient().getPage(view, "configure").getFormByName("viewConfig");
        form.getInputByName("_.includeRegex").setValue("");
        j.submit(form);

        assertNull(view.getSections().iterator().next().getIncludeRegex());
    }

    @Test
    void viewListingSectionWithoutViewsCanBeConfigured() throws Exception {
        j.jenkins.addView(new ListView("other"));
        ViewListingSection section = new ViewListingSection("views", Width.FULL, Positioning.CENTER, null, 1);
        SectionedView view = addView(section);

        // the configure page asks this for every view
        assertFalse(section.isChecked("other"));
        j.submit(j.createWebClient().getPage(view, "configure").getFormByName("viewConfig"));
        j.createWebClient().getPage(view);
    }

    /** A view that holds a sectioned view, like those of the Nested View plugin. */
    private static class ParentView extends ListView implements ViewGroup {

        private final SectionedView child = new ChildView(this);

        ParentView() {
            super("parent");
        }

        @Override
        public Collection<View> getViews() {
            return List.of(child);
        }

        @Override
        public View getView(String name) {
            return child.getViewName().equals(name) ? child : null;
        }

        @Override
        public boolean canDelete(View view) {
            return false;
        }

        @Override
        public void deleteView(View view) {}

        @Override
        public void onViewRenamed(View view, String oldName, String newName) {}

        @Override
        public ViewsTabBar getViewsTabBar() {
            return new DefaultViewsTabBar();
        }
    }

    private static class ChildView extends SectionedView {

        ChildView(ViewGroup owner) {
            super("child");
            this.owner = owner;
        }
    }
}
