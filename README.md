# Jenkins Sectioned View Plugin

[![Jenkins Plugin](https://img.shields.io/jenkins/plugin/v/sectioned-view.svg)](https://plugins.jenkins.io/sectioned-view)
[![Changelog](https://img.shields.io/github/v/tag/jenkinsci/sectioned-view-plugin?label=changelog)](https://github.com/jenkinsci/sectioned-view-plugin/releases)
[![Jenkins Plugin Installs](https://img.shields.io/jenkins/plugin/i/sectioned-view.svg?color=blue)](https://plugins.jenkins.io/sectioned-view)
[![Contributors](https://img.shields.io/github/contributors/jenkinsci/sectioned-view-plugin.svg)](https://github.com/jenkinsci/sectioned-view-plugin/graphs/contributors)

Provides a new view implementation that can be divided into sections. Each section can display different information about the selected jobs. An extension point is also provided to define new types of sections.

![Example of a sectioned view](images/sectioned-view_layout.png)

## Section types

You can combine any number of these sections in a view:

| Section | What it shows |
|---|---|
| **List View Section** | A list of jobs with configurable columns |
| **Test Result Section** | Test result trend graphs for the selected jobs |
| **Job Graphs Section** | All supported trend graphs for the selected jobs, one row per job |
| **Text Section** | A block of text, plain or styled as a note, info, warning or tip |
| **View Listing Section** | Links to other views |
| **Folder Listing Section** | Links to folders and their contents. Requires the [Folders plugin](https://plugins.jenkins.io/cloudbees-folder/) |

## Creating a sectioned view

Create a new view and select "Sectioned View" as its type.

![Selecting Sectioned View when creating a view](images/addview.png)

Then use "Add Section" to add sections. Drag a section by its handle to change the order.

![Adding sections to a view](images/configuration.png)

### Common options

Every section has an optional name, which is shown as its heading. The "Advanced" area of each section has these options:

- **Width**: Full, 1/2, 1/3 or 2/3 of the page.
- **Align**: Center, Left or Right. Combine it with the width to place sections side by side, for example a 2/3 section on the left and a 1/3 section on the right.

Section names go through the markup formatter configured in Jenkins, so they can contain HTML if the formatter allows it.

### Selecting jobs

The List View, Test Result and Job Graphs sections let you choose jobs in the "Advanced" area:

- Tick individual jobs.
- Use a regular expression to include every job whose whole name matches. Select the option next to it to also search in subfolders. Jobs in folders are matched by their path, for example `platform/auth-service`.
- Add job filters to narrow down the result.

Jobs that the current user is not allowed to read are left out.

### List View Section

Choose which columns to show and in which order. In narrow sections, remove a few columns so that the table fits.

### Test Result and Job Graphs sections

Both show the test result trend of each selected job. A trend needs at least two builds with test results.

The Job Graphs Section can also show trends of some older static analysis plugins. Trends from the [Warnings plugin](https://plugins.jenkins.io/warnings-ng/) are not supported.

### Text Section

Enter the text and choose a style. The text also goes through the configured markup formatter.

<img src="images/text-section-styles.png" alt="Text section styles: none, note, info, warning and tip" width="360">

### View Listing Section

Select the views you want to list. Each selected view is given its own box, and "Columns" sets how many boxes are placed next to each other. You can select views on the same level as the sectioned view, and any views nested below them.

If you use the [Nested View plugin](https://plugins.jenkins.io/nested-view/), the views inside a selected view are listed in its box.

![Configuring a View Listing Section](images/sectioned-view_view-listing-config.png)

### Folder Listing Section

Select the folders you want to list. The "Advanced" area has these additional options:

- **Columns**: how many folder boxes are placed next to each other.
- **Levels**: how many levels of subfolders to show.
- **Hide Jobs**: show only folders.
- **Regex Filter**: show only subfolders and jobs whose name matches. The contents of a subfolder that doesn't match are hidden too.

![Configuring a Folder Listing Section](images/folder-listing-config.png)

## Linking to a section

Since version 1.34, each section has an anchor based on its name, so `/view/Nightly/#section-test-results` opens the view at the "Test results" section. Hover over a section heading and click the `#` to get its link. The anchor changes when you rename the section.

## Configuration as Code

Sectioned views can be defined with the [Configuration as Code plugin](https://plugins.jenkins.io/configuration-as-code/):

```yaml
jenkins:
  views:
    - sectioned:
        name: "Team overview"
        sections:
          - listViewSection:
              name: "Main builds"
              width: FULL
              alignment: CENTER
              jobNames:
                - "web-shop"
                - "checkout-api"
              columns:
                - "status"
                - "jobName"
                - "lastSuccess"
                - "lastDuration"
```

## Extensions

New section types can be implemented by extending `SectionedViewSection` as shown below:

```java
public class MyCustomViewSection extends SectionedViewSection {

    @DataBoundConstructor
    public MyCustomViewSection(String name, Width width, Positioning alignment) {
        super(name, width, alignment);
    }

    @Extension
    public static final class DescriptorImpl extends SectionedViewSectionDescriptor {

        @Override
        public String getDisplayName() {
            return "My Custom Section";
        }
    }
}
```

Then create `src/main/resources/<package>/MyCustomViewSection/main.jelly` to display the jobs in this section:

```xml
<?jelly escape-by-default='true'?>
<j:jelly xmlns:j="jelly:core">
  <j:set var="sectionItems" value="${section.getItems(it.ownerItemGroup)}"/>
  <j:if test="${section.name.length() > 0}">
    <h2>${section.name}</h2>
  </j:if>
  <j:if test="${empty(sectionItems)}">
    <p>No jobs in this section.</p>
  </j:if>
  <j:forEach var="job" items="${sectionItems}">
    <p>${job.fullDisplayName}</p>
  </j:forEach>
</j:jelly>
```
