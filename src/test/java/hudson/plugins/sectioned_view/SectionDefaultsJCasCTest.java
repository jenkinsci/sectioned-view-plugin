package hudson.plugins.sectioned_view;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.cloudbees.hudson.plugins.folder.Folder;
import hudson.plugins.sectioned_view.SectionedViewSection.Positioning;
import hudson.plugins.sectioned_view.SectionedViewSection.Width;
import io.jenkins.plugins.casc.misc.ConfiguredWithCode;
import io.jenkins.plugins.casc.misc.JenkinsConfiguredWithCodeRule;
import io.jenkins.plugins.casc.misc.junit.jupiter.WithJenkinsConfiguredWithCode;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;

@WithJenkinsConfiguredWithCode
class SectionDefaultsJCasCTest {

    @Test
    @ConfiguredWithCode("section-defaults.yaml")
    void optionalSettingsCanBeLeftOut(JenkinsConfiguredWithCodeRule r) throws Exception {
        r.jenkins.createProject(Folder.class, "folder");
        SectionedView view = (SectionedView) r.jenkins.getView("test");

        assertFalse(view.isStackWhenNarrow());
        for (SectionedViewSection section : view.getSections()) {
            assertEquals(!"List without counts".equals(section.getName()), section.isShowStatusCounts(), section.getName());
            assertEquals(Width.FULL, section.getWidth(), section.getName());
            assertEquals(Positioning.CENTER, section.getAlignment(), section.getName());
            if (section instanceof TextSection) {
                assertEquals(TextSection.Style.NONE, ((TextSection) section).getStyle());
            }
        }

        // one card for the folder, one for the view
        HtmlPage page = r.createWebClient().getPage(view);
        assertThat(page.querySelectorAll(".sectioned-view-card"), hasSize(2));

        r.submit(r.createWebClient().getPage(view, "configure").getFormByName("viewConfig"));
        assertThat(r.createWebClient().getPage(view).querySelectorAll(".sectioned-view-card"), hasSize(2));
    }
}
